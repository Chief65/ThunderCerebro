import { escHtml } from "./api.js";

export function highlightCode(code, lang = "") {
  const l = (lang || "").toLowerCase();
  let html = escHtml(code);
  if (l === "json" || l === ".json") {
    html = html
      .replace(/(&quot;[^&]*?&quot;)(\s*:)/g, '<span class="tok-key">$1</span>$2')
      .replace(/:\s*(&quot;[^&]*?&quot;)/g, ': <span class="tok-str">$1</span>')
      .replace(/\b(-?\d+(?:\.\d+)?|true|false|null)\b/g, '<span class="tok-num">$1</span>');
    return html;
  }
  if (l === "yml" || l === "yaml" || l === ".yml" || l === ".yaml") {
    return html
      .split("\n")
      .map((line) => {
        if (/^\s*#/.test(line)) return `<span class="tok-com">${line}</span>`;
        return line
          .replace(/^(\s*[\w.-]+)(:)/, '<span class="tok-key">$1</span>$2')
          .replace(/(&quot;[^&]*?&quot;|&#39;[^']*?&#39;|'[^']*?')/g, '<span class="tok-str">$1</span>');
      })
      .join("\n");
  }
  // Java / Python / JS / Shell
  const kw = /\b(public|private|protected|class|interface|enum|extends|implements|static|final|void|return|if|else|for|while|try|catch|new|import|package|def|async|await|const|let|var|from|export|true|false|null|None|True|False)\b/g;
  return html
    .split("\n")
    .map((line) => {
      if (/^\s*(\/\/|#)/.test(line)) return `<span class="tok-com">${line}</span>`;
      return line
        .replace(/(&quot;[^&]*?&quot;)/g, '<span class="tok-str">$1</span>')
        .replace(kw, '<span class="tok-kw">$1</span>')
        .replace(/\b(\d+(?:\.\d+)?)\b/g, '<span class="tok-num">$1</span>');
    })
    .join("\n");
}

export function renderCodeWithLines(code, ext = "") {
  const highlighted = highlightCode(code, ext).split("\n");
  return `<div class="code-viewer">${highlighted
    .map((line, i) => `<div class="code-line"><span class="code-ln">${i + 1}</span><span>${line || " "}</span></div>`)
    .join("")}</div>`;
}

export function renderMarkdown(md) {
  const text = String(md || "").replace(/\r\n/g, "\n");
  // Quitar frontmatter YAML si existe
  const body = text.replace(/^---\n[\s\S]*?\n---\n?/, "");
  const lines = body.split("\n");
  const toc = [];
  let html = "";
  let i = 0;

  const inline = (s) =>
    escHtml(s)
      .replace(/`([^`]+)`/g, "<code>$1</code>")
      .replace(/\*\*([^*]+)\*\*/g, "<strong>$1</strong>")
      .replace(/\*([^*]+)\*/g, "<em>$1</em>")
      .replace(/\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)/g, '<a href="$2" target="_blank" rel="noopener noreferrer">$1</a>');

  while (i < lines.length) {
    const line = lines[i];

    // Code block
    if (line.startsWith("```")) {
      const lang = line.slice(3).trim();
      const buf = [];
      i++;
      while (i < lines.length && !lines[i].startsWith("```")) {
        buf.push(lines[i]);
        i++;
      }
      i++;
      const raw = buf.join("\n");
      const enc = encodeURIComponent(raw);
      html += `<div class="md-pre-wrap"><div class="md-pre-head"><span>${escHtml(lang || "text")}</span><button class="btn btn-ghost btn-sm" data-copy-enc="${enc}">Copiar</button></div><pre><code>${highlightCode(raw, lang)}</code></pre></div>`;
      continue;
    }

    // Headings
    const hm = line.match(/^(#{1,4})\s+(.+)$/);
    if (hm) {
      const lvl = hm[1].length;
      const title = hm[2].trim();
      const id = `h-${toc.length}-${title.toLowerCase().replace(/[^a-z0-9]+/g, "-")}`;
      if (lvl >= 2 && lvl <= 3) toc.push({ level: lvl, id, title });
      html += `<h${lvl} id="${id}">${inline(title)}</h${lvl}>`;
      i++;
      continue;
    }

    // Table
    if (line.includes("|") && i + 1 < lines.length && /^\s*\|?[\s:-]+\|/.test(lines[i + 1])) {
      const splitRow = (r) => r.trim().replace(/^\|/, "").replace(/\|$/, "").split("|").map((c) => c.trim());
      const headers = splitRow(line);
      i += 2;
      const rows = [];
      while (i < lines.length && lines[i].includes("|") && lines[i].trim() !== "") {
        rows.push(splitRow(lines[i]));
        i++;
      }
      html += `<table><thead><tr>${headers.map((h) => `<th>${inline(h)}</th>`).join("")}</tr></thead><tbody>${rows
        .map((r) => `<tr>${r.map((c) => `<td>${inline(c)}</td>`).join("")}</tr>`)
        .join("")}</tbody></table>`;
      continue;
    }

    // Blockquote
    if (line.startsWith(">")) {
      const q = [];
      while (i < lines.length && lines[i].startsWith(">")) {
        q.push(lines[i].replace(/^>\s?/, ""));
        i++;
      }
      html += `<blockquote>${q.map(inline).join("<br>")}</blockquote>`;
      continue;
    }

    // Lists
    if (/^\s*[-*]\s+/.test(line)) {
      const items = [];
      while (i < lines.length && /^\s*[-*]\s+/.test(lines[i])) {
        items.push(lines[i].replace(/^\s*[-*]\s+/, ""));
        i++;
      }
      html += `<ul>${items.map((it) => `<li>${inline(it)}</li>`).join("")}</ul>`;
      continue;
    }
    if (/^\s*\d+\.\s+/.test(line)) {
      const items = [];
      while (i < lines.length && /^\s*\d+\.\s+/.test(lines[i])) {
        items.push(lines[i].replace(/^\s*\d+\.\s+/, ""));
        i++;
      }
      html += `<ol>${items.map((it) => `<li>${inline(it)}</li>`).join("")}</ol>`;
      continue;
    }

    if (/^---+$/.test(line.trim())) {
      html += `<hr style="border:0;border-top:1px solid var(--border-subtle);margin:1.2em 0" />`;
      i++;
      continue;
    }

    if (!line.trim()) {
      i++;
      continue;
    }

    const para = [];
    while (i < lines.length && lines[i].trim() && !lines[i].startsWith("#") && !lines[i].startsWith("```") && !lines[i].startsWith(">") && !/^\s*[-*]\s+/.test(lines[i])) {
      para.push(lines[i]);
      i++;
    }
    html += `<p>${inline(para.join(" "))}</p>`;
  }

  return { html, toc };
}
