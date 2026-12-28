"""
ThunderRemote - Incremental Live Antigravity CLI Transcript Reader
Optimizations:
- Incremental byte-offset tailing (never re-parses the whole file on updates)
- Lazy full-transcript resolution only when 'content' is truncated
- Strict regex conv_id validation (zero path traversal)
"""

import datetime
import glob
import json
import os
import re
from typing import Dict, List, Optional, Tuple

BRAIN_DIR = os.path.expandvars(r"%USERPROFILE%\.gemini\antigravity-cli\brain")
CONV_ID_RE = re.compile(r"^[a-fA-F0-9\-]{8,64}$")
USER_REQ_RE = re.compile(r"<USER_REQUEST>\s*(.*?)\s*</USER_REQUEST>", re.DOTALL)


def _transcript_path(conv_id: str, full: bool = False) -> Optional[str]:
    if not conv_id or not CONV_ID_RE.match(conv_id):
        return None
    fname = "transcript_full.jsonl" if full else "transcript.jsonl"
    p = os.path.join(BRAIN_DIR, conv_id, ".system_generated", "logs", fname)
    return p if os.path.isfile(p) else None


def get_latest_conv_id() -> Optional[str]:
    pattern = os.path.join(BRAIN_DIR, "*", ".system_generated", "logs", "transcript.jsonl")
    files = glob.glob(pattern)
    if not files:
        return None
    latest = max(files, key=lambda p: os.path.getmtime(p))
    return os.path.basename(os.path.dirname(os.path.dirname(os.path.dirname(latest))))


def _extract_user_text(raw: str) -> str:
    m = USER_REQ_RE.search(raw)
    return m.group(1).strip() if m else raw.strip()


def _fmt_time(iso_str: str) -> str:
    if not iso_str:
        return ""
    try:
        dt = datetime.datetime.fromisoformat(iso_str.replace("Z", "+00:00"))
        return dt.astimezone().strftime("%H:%M")
    except Exception:
        return ""


def _summarize_tool_call(tc: Dict) -> Dict:
    name = str(tc.get("name", "tool"))
    args = tc.get("args") or {}
    if not isinstance(args, dict):
        return {"name": name, "summary": ""}
    if args.get("toolSummary"):
        summary = str(args["toolSummary"])
    elif args.get("Path"):
        summary = os.path.basename(str(args["Path"]))
    elif args.get("query"):
        summary = str(args["query"])[:64]
    elif args.get("DurationSeconds"):
        summary = f"timer {args['DurationSeconds']}s"
    elif args.get("steps") and isinstance(args["steps"], list):
        active = [s.get("title", "") for s in args["steps"] if isinstance(s, dict) and s.get("status") == "in_progress"]
        summary = active[0] if active else f"{len(args['steps'])} pasos"
    elif args.get("CommandLine"):
        summary = str(args["CommandLine"]).strip().splitlines()[0][:64]
    else:
        summary = ""
    return {"name": name, "summary": summary[:76]}


def list_conversations(limit: int = 12) -> List[Dict]:
    pattern = os.path.join(BRAIN_DIR, "*", ".system_generated", "logs", "transcript.jsonl")
    files = glob.glob(pattern)
    files.sort(key=lambda p: os.path.getmtime(p), reverse=True)
    result = []
    for p in files[:limit]:
        cid = os.path.basename(os.path.dirname(os.path.dirname(os.path.dirname(p))))
        mtime = os.path.getmtime(p)
        title = cid[:8]
        try:
            with open(p, "r", encoding="utf-8", errors="replace") as f:
                for _ in range(80):
                    line = f.readline()
                    if not line:
                        break
                    obj = json.loads(line)
                    if obj.get("source") == "USER_EXPLICIT" and obj.get("type") == "USER_INPUT":
                        txt = _extract_user_text(str(obj.get("content", "")))
                        if txt:
                            title = txt.replace("\n", " ")[:46]
                            break
        except Exception:
            pass
        result.append({"id": cid, "short_id": cid[:8], "title": title, "mtime": mtime})
    return result


class IncrementalTranscriptTracker:
    """Keeps parsed events in memory and tails only newly appended JSONL bytes."""

    def __init__(self, max_events: int = 90):
        self.max_events = max_events
        self.active_cid: Optional[str] = None
        self.byte_offset: int = 0
        self.line_count: int = 0
        self.last_mtime: float = 0.0
        self.last_size: int = 0
        self.events: List[Dict] = []
        self.busy: bool = False
        self.revision: int = 0

    def _reset(self, cid: Optional[str]):
        self.active_cid = cid
        self.byte_offset = 0
        self.line_count = 0
        self.last_mtime = 0.0
        self.last_size = 0
        self.events = []
        self.busy = False

    def _resolve_full_content(self, cid: str, line_idx: int) -> Optional[str]:
        full_path = _transcript_path(cid, full=True)
        if not full_path:
            return None
        try:
            with open(full_path, "r", encoding="utf-8", errors="replace") as ff:
                for i, raw in enumerate(ff):
                    if i == line_idx:
                        return json.loads(raw).get("content")
        except Exception:
            return None
        return None

    def poll(self, requested_conv_id: str = "auto", force_full: bool = False) -> Optional[Dict]:
        """
        Check for transcript changes.
        Returns None if unchanged, or a payload dict:
          - {"mode": "full", "conv_id", "short_id", "busy", "events"}
          - {"mode": "delta", "conv_id", "short_id", "busy", "appended", "replace_last"}
        """
        cid = get_latest_conv_id() if not requested_conv_id or requested_conv_id == "auto" else requested_conv_id
        if not cid:
            if force_full:
                return {"mode": "full", "conv_id": "", "short_id": "", "busy": False, "events": []}
            return None

        path = _transcript_path(cid, full=False)
        if not path:
            if force_full:
                return {"mode": "full", "conv_id": cid, "short_id": cid[:8], "busy": False, "events": []}
            return None

        st = os.stat(path)
        switched = cid != self.active_cid or st.st_size < self.byte_offset
        if switched:
            self._reset(cid)

        unchanged = (not switched) and (st.st_size == self.last_size) and (st.st_mtime == self.last_mtime)
        if unchanged:
            if force_full:
                return {
                    "mode": "full",
                    "conv_id": cid,
                    "short_id": cid[:8],
                    "busy": self.busy,
                    "events": self.events[-self.max_events:],
                }
            return None

        # Read only newly appended bytes
        with open(path, "rb") as bf:
            bf.seek(self.byte_offset)
            chunk = bf.read()

        # Only process complete newline-terminated lines so partial writes are never misparsed
        last_nl = chunk.rfind(b"\n")
        if last_nl == -1:
            if force_full:
                return {
                    "mode": "full",
                    "conv_id": cid,
                    "short_id": cid[:8],
                    "busy": self.busy,
                    "events": self.events[-self.max_events:],
                }
            return None

        complete_bytes = chunk[: last_nl + 1]
        self.byte_offset += len(complete_bytes)
        self.last_mtime = st.st_mtime
        self.last_size = st.st_size

        new_lines = complete_bytes.decode("utf-8", errors="replace").splitlines()
        appended: List[Dict] = []
        replace_last: Optional[Dict] = None
        last_obj = None

        for raw in new_lines:
            idx = self.line_count
            self.line_count += 1
            raw = raw.strip()
            if not raw:
                continue
            try:
                obj = json.loads(raw)
            except Exception:
                continue

            last_obj = obj
            etype = obj.get("type", "")
            source = obj.get("source", "")
            step = obj.get("step_index", idx)
            tstr = _fmt_time(str(obj.get("created_at", "")))
            trunc = obj.get("truncated_fields") or []

            if source == "USER_EXPLICIT" and etype == "USER_INPUT":
                content = obj.get("content", "")
                if "content" in trunc:
                    fc = self._resolve_full_content(cid, idx)
                    if fc is not None:
                        content = fc
                text = _extract_user_text(str(content))
                if text:
                    ev = {"kind": "user", "step": step, "time": tstr, "text": text}
                    self.events.append(ev)
                    appended.append(ev)

            elif etype == "PLANNER_RESPONSE":
                tcs = obj.get("tool_calls")
                if isinstance(tcs, list) and tcs:
                    items = [_summarize_tool_call(tc) for tc in tcs if isinstance(tc, dict)]
                    if self.events and self.events[-1]["kind"] == "tools":
                        self.events[-1]["items"].extend(items)
                        self.events[-1]["step"] = step
                        self.events[-1]["time"] = tstr
                        if not appended:
                            replace_last = self.events[-1]
                    else:
                        ev = {"kind": "tools", "step": step, "time": tstr, "items": items}
                        self.events.append(ev)
                        appended.append(ev)

                content = obj.get("content")
                if content:
                    if "content" in trunc:
                        fc = self._resolve_full_content(cid, idx)
                        if fc is not None:
                            content = fc
                    txt = str(content).strip()
                    if txt:
                        ev = {"kind": "assistant", "step": step, "time": tstr, "text": txt}
                        self.events.append(ev)
                        appended.append(ev)

        if len(self.events) > self.max_events * 2:
            self.events = self.events[-self.max_events:]

        prev_busy = self.busy
        if last_obj is not None:
            lt = last_obj.get("type", "")
            ls = last_obj.get("source", "")
            if ls == "USER_EXPLICIT" and lt == "USER_INPUT":
                self.busy = True
            elif lt == "GENERIC":
                self.busy = True
            elif lt == "PLANNER_RESPONSE" and last_obj.get("tool_calls") and not last_obj.get("content"):
                self.busy = True
            elif lt == "PLANNER_RESPONSE" and last_obj.get("content"):
                self.busy = False

        if switched or force_full:
            return {
                "mode": "full",
                "conv_id": cid,
                "short_id": cid[:8],
                "busy": self.busy,
                "events": self.events[-self.max_events:],
            }

        if appended or replace_last is not None or self.busy != prev_busy:
            return {
                "mode": "delta",
                "conv_id": cid,
                "short_id": cid[:8],
                "busy": self.busy,
                "replace_last": replace_last,
                "appended": appended,
            }
        return None
