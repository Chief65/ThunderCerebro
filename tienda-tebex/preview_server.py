import http.server
import json
import os
import re
import socketserver
import time
import urllib.parse
import urllib.request
from http import cookies
from jinja2 import BaseLoader, ChainableUndefined, Environment, TemplateNotFound

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
THEME_DIR = os.path.join(BASE_DIR, "theme")
ASSETS_DIR = os.path.join(THEME_DIR, "Assets")
VISOR_DIR = os.path.join(BASE_DIR, "visor-miniaturas")

PORT = int(os.environ.get("PORT", "3000"))
TEBEX_PUBLIC_TOKEN = "p42r-a6e3b70e3dd621852bacd1346cd7aa605232ca82"

_tebex_cache = {"ts": 0, "account": None, "categories": []}


def fetch_tebex_json(endpoint: str):
    url = f"https://headless.tebex.io/api/accounts/{TEBEX_PUBLIC_TOKEN}{endpoint}"
    req = urllib.request.Request(url, headers={"Accept": "application/json", "User-Agent": "ThunderMC-Preview/1.0"})
    with urllib.request.urlopen(req, timeout=3) as resp:
        return json.loads(resp.read().decode("utf-8"))


def get_tebex_data():
    now = time.time()
    if now - _tebex_cache["ts"] < 60 and _tebex_cache["account"] is not None:
        return _tebex_cache
    try:
        acc_res = fetch_tebex_json("")
        cat_res = fetch_tebex_json("/categories?includePackages=1")
        _tebex_cache["account"] = acc_res.get("data", acc_res)
        _tebex_cache["categories"] = cat_res.get("data", [])
        _tebex_cache["ts"] = now
    except Exception as exc:
        print(f"[Tebex API] Fallback local ({exc})")
        if _tebex_cache["account"] is None:
            _tebex_cache["account"] = {
                "name": "ThunderMC",
                "currency": "USD",
                "webstore_url": "tienda.thundermc.es",
            }
            _tebex_cache["categories"] = []
    return _tebex_cache


def convert_twig_ternary(expr: str) -> str:
    """Convierte 'cond ? a : b' de Twig a '(a) if (cond) else (b)' respetando comillas y paréntesis."""
    # Solo actuar si hay '?' fuera de comillas
    q_idx = -1
    c_idx = -1
    depth = 0
    in_quote = None
    i = 0
    while i < len(expr):
        ch = expr[i]
        if in_quote:
            if ch == "\\" and i + 1 < len(expr):
                i += 2
                continue
            if ch == in_quote:
                in_quote = None
        else:
            if ch in ("'", '"'):
                in_quote = ch
            elif ch in ("(", "[", "{"):
                depth += 1
            elif ch in (")", "]", "}"):
                depth = max(0, depth - 1)
            elif depth == 0:
                if ch == "?" and q_idx == -1:
                    # Evitar '??'
                    if i + 1 < len(expr) and expr[i + 1] == "?":
                        i += 2
                        continue
                    q_idx = i
                elif ch == ":" and q_idx != -1:
                    c_idx = i
                    break
        i += 1
    if q_idx != -1 and c_idx != -1:
        cond = expr[:q_idx].strip()
        true_part = expr[q_idx + 1:c_idx].strip()
        false_part = convert_twig_ternary(expr[c_idx + 1:].strip())
        return f"({true_part} if ({cond}) else {false_part})"
    return expr


def preprocess_twig(source: str) -> str:
    """Adapta sintaxis Twig de Tebex a Jinja2."""
    # Comentarios Twig {# ... #} se mantienen compatibles en Jinja2
    # Tags básicos
    source = re.sub(r"\{%\s*elseif\b", "{% elif", source)
    source = re.sub(r"\{%\s*verbatim\s*%\}", "{% raw %}", source)
    source = re.sub(r"\{%\s*endverbatim\s*%\}", "{% endraw %}", source)

    # Filtros Twig -> Jinja2
    source = re.sub(r"\|\s*raw\b", "|safe", source)
    source = re.sub(r"\|\s*escape\b", "|e", source)
    source = re.sub(r"\|\s*json_encode\b", "|tojson", source)

    # Convertir ternarios dentro de {{ ... }} y {% set ... %} / {% if ... %}
    def replace_block(m):
        opener, inner, closer = m.group(1), m.group(2), m.group(3)
        if "?" in inner and ":" in inner:
            if opener.startswith("{%"):
                # Solo en set x = ...
                set_m = re.match(r"^(\s*set\s+[a-zA-Z_]\w*\s*=\s*)(.+)$", inner, re.S)
                if set_m:
                    return f"{opener}{set_m.group(1)}{convert_twig_ternary(set_m.group(2))}{closer}"
            else:
                return f"{opener}{convert_twig_ternary(inner)}{closer}"
        return m.group(0)

    source = re.sub(r"(\{\{-?\s*)(.+?)(\s*-?\}\})", replace_block, source, flags=re.S)
    source = re.sub(r"(\{%-?\s*)(set\s+.+?)(\s*-?%\})", replace_block, source, flags=re.S)
    source = re.sub(
        r"(\{%-?\s*for\s+[a-zA-Z_]\w*\s*,\s*[a-zA-Z_]\w*\s+in\s+)(.+?)(\s*-?%\})",
        r"\1_twig_iter(\2)\3",
        source,
    )
    return source


class TebexLoader(BaseLoader):
    def get_source(self, environment, template):
        rel = template.lstrip("/\\")
        candidates = [
            os.path.join(THEME_DIR, rel),
            os.path.join(ASSETS_DIR, rel),
        ]
        for path in candidates:
            if os.path.isfile(path):
                with open(path, "r", encoding="utf-8") as f:
                    raw_src = f.read()
                converted = preprocess_twig(raw_src)
                return converted, path, lambda: True
        raise TemplateNotFound(template)


def create_env(current_path="/"):
    env = Environment(loader=TebexLoader(), autoescape=False, undefined=ChainableUndefined)

    config_map = {
        "theme-color": "#facc15",
        "site-description": "Tienda Oficial de ThunderMC - Minecraft 1.21.11 RPG & Network",
        "og-image": "/Assets/banner_tienda_oficial.jpg",
        "background-image": "/Assets/thunder-night-clouds.png",
        "background-size": "cover",
        "store_theme": "default",
        "modal_type": "sidebar",
        "currency": "USD",
        "category_navigation": "topbar",
        "announcement": "enabled",
        "announcementText": "TIENDA OFICIAL THUNDERMC — PREVIEW LOCAL",
        "announcementLink": "/tienda",
        "announcementLinkText": "Ir al catálogo",
        "sidebar_position": "right",
        "header_layout": "modern",
        "serverType": "Minecraft",
        "bedrockPrefix": ".",
        "discord_invite": "https://discord.gg/thundermc",
        "trademark": "enabled",
        "cordarium": "disabled",
    }

    env.globals["config"] = lambda k: config_map.get(k, "")
    env.globals["__"] = lambda k, *args: k
    env.globals["asset"] = lambda k: "/Assets/" + str(k).lstrip("/")
    env.globals["path"] = lambda: current_path
    env.globals["colors"] = ""
    env.globals["_twig_iter"] = lambda x: x.items() if isinstance(x, dict) else x

    import html as html_mod

    def twig_escape(v, strategy="html"):
        s = "" if v is None else str(v)
        if strategy == "url":
            return urllib.parse.quote(s, safe="")
        if strategy == "js":
            return json.dumps(s)[1:-1]
        return html_mod.escape(s, quote=True)

    env.filters["e"] = twig_escape
    env.filters["escape"] = twig_escape
    env.filters["money"] = lambda v: f"{float(v or 0):.2f}"
    env.filters["split"] = lambda v, sep="": str(v).split(sep) if sep else list(str(v))
    env.filters["date"] = lambda v, fmt="Y": "2026"
    env.filters["number_format"] = lambda v, dec=2: f"{float(v or 0):.{dec}f}"

    return env


def build_context(req_path: str, username: str, page_info: dict, extra: dict = None):
    tebex = get_tebex_data()
    acc = tebex["account"] or {}
    cats = tebex["categories"] or []
    currency = acc.get("currency", "USD")
    store_info = {
        "name": acc.get("name", "ThunderMC"),
        "currency": currency,
        "currency_symbol": "€" if currency == "EUR" else "$",
        "logo": acc.get("logo") or "/Assets/thunder_logo.png",
        "favicon": "/Assets/favicon.png",
        "subdomain": acc.get("webstore_url") or "tienda.thundermc.es",
        "categories": cats,
        "online_players": 148,
        "server_ip": "thundermc.es",
        "css": "",
    }
    basket = {
        "ign": username,
        "username": username,
        "packages": [],
        "price": "0.00",
        "currency": currency,
    }
    ctx = {
        "store": store_info,
        "basket": basket,
        "page": page_info,
        "categories": cats,
        "lang": {
            "guest": "Iniciar Sesión",
            "empty_cart": "Carrito vacío",
            "click_to_login": "Ingresa tu Nick",
            "free_basket": "Gratis",
        },
    }
    if extra:
        ctx.update(extra)
    return ctx


MIME_TYPES = {
    ".html": "text/html; charset=utf-8",
    ".css": "text/css; charset=utf-8",
    ".js": "application/javascript; charset=utf-8",
    ".json": "application/json; charset=utf-8",
    ".png": "image/png",
    ".jpg": "image/jpeg",
    ".jpeg": "image/jpeg",
    ".webp": "image/webp",
    ".gif": "image/gif",
    ".svg": "image/svg+xml",
    ".woff2": "font/woff2",
    ".woff": "font/woff",
    ".ttf": "font/ttf",
    ".ico": "image/x-icon",
}


class PreviewHandler(http.server.BaseHTTPRequestHandler):
    def log_message(self, format, *args):
        print(f"[{self.command}] {self.path} -> {args[1] if len(args) > 1 else ''}")

    def get_session_user(self):
        cookie_hdr = self.headers.get("Cookie", "")
        if cookie_hdr:
            c = cookies.SimpleCookie()
            c.load(cookie_hdr)
            if "tz_preview_user" in c:
                val = urllib.parse.unquote(c["tz_preview_user"].value).strip()
                return val or None
        return "Dragonmil65"  # Usuario por defecto para poder ver el catálogo en /tienda

    def send_html(self, html: str, status: int = 200, extra_headers: dict = None):
        data = html.encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", "no-store, no-cache, must-revalidate")
        if extra_headers:
            for k, v in extra_headers.items():
                self.send_header(k, v)
        self.end_headers()
        self.wfile.write(data)

    def serve_static(self, base_dir: str, rel_path: str):
        safe_rel = os.path.normpath(urllib.parse.unquote(rel_path)).lstrip("\\/")
        full_path = os.path.abspath(os.path.join(base_dir, safe_rel))
        if not full_path.startswith(os.path.abspath(base_dir)) or not os.path.isfile(full_path):
            self.send_error(404, "Archivo no encontrado")
            return
        ext = os.path.splitext(full_path)[1].lower()
        mime = MIME_TYPES.get(ext, "application/octet-stream")
        with open(full_path, "rb") as f:
            data = f.read()
        self.send_response(200)
        self.send_header("Content-Type", mime)
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(data)

    def render_template(self, tpl_name: str, page_info: dict, extra: dict = None):
        parsed = urllib.parse.urlparse(self.path)
        env = create_env(self.path)
        user = self.get_session_user()
        qs = urllib.parse.parse_qs(parsed.query)
        if "guest" in qs:
            user = None
        elif "user" in qs and qs["user"][0].strip():
            user = qs["user"][0].strip()
        ctx = build_context(self.path, user, page_info, extra)
        try:
            tpl = env.get_template(tpl_name)
            html = tpl.render(**ctx)
            self.send_html(html)
        except Exception as exc:
            import traceback
            tb = traceback.format_exc()
            self.send_html(
                f"<pre style='background:#0f172a;color:#f87171;padding:24px;font-family:monospace;white-space:pre-wrap;'>{tb}</pre>",
                status=500,
            )

    def do_GET(self):
        parsed = urllib.parse.urlparse(self.path)
        path = parsed.path

        if path.startswith("/Assets/"):
            self.serve_static(ASSETS_DIR, path[len("/Assets/"):])
            return
        if path.startswith("/visor-miniaturas/"):
            rel = path[len("/visor-miniaturas/"):] or "index.html"
            self.serve_static(VISOR_DIR, rel)
            return

        if path == "/" or path == "/index.html":
            self.render_template("index.html", {"title": "Inicio", "category": "index", "slug": "", "message": {"display": False}})
        elif path == "/tienda" or path.startswith("/tienda/"):
            self.render_template("cmspage.html", {"title": "Tienda", "category": "cms", "slug": "tienda", "content": "", "message": {"display": False}})
        elif path.startswith("/category/"):
            slug = path[len("/category/"):].strip("/")
            tebex = get_tebex_data()
            matched = next((c for c in tebex["categories"] if str(c.get("slug")) == slug or str(c.get("id")) == slug), None)
            if not matched:
                for c in tebex["categories"]:
                    for sc in c.get("subcategories", []):
                        if str(sc.get("slug")) == slug or str(sc.get("id")) == slug:
                            matched = sc
                            break
            cat_obj = matched or {"id": slug, "name": slug.capitalize(), "slug": slug, "packages": [], "subcategories": []}
            self.render_template("category.html", {"title": cat_obj.get("name", "Categoría"), "category": cat_obj.get("id"), "slug": slug, "message": {"display": False}}, {"category": cat_obj})
        elif path.startswith("/package/"):
            pkg_id = path[len("/package/"):].strip("/")
            self.render_template("package.html", {"title": f"Paquete {pkg_id}", "category": "package", "message": {"display": False}}, {"package": {"id": pkg_id, "name": f"Paquete #{pkg_id}", "price": 9.99, "description": ""}})
        elif path == "/checkout":
            self.render_template("checkout.html", {"title": "Checkout", "category": "checkout", "message": {"display": False}})
        elif path == "/username":
            self.render_template("username.html", {"title": "Iniciar sesión", "category": "username", "message": {"display": False}})
        elif path == "/logout":
            self.send_response(302)
            self.send_header("Set-Cookie", "tz_preview_user=; Path=/; Max-Age=0")
            self.send_header("Location", "/tienda?guest=1")
            self.end_headers()
        else:
            self.send_html(f"<h2>404 - Ruta no encontrada: {path}</h2><p><a href='/'>Inicio</a> | <a href='/tienda'>Tienda</a></p>", status=404)

    def do_POST(self):
        parsed = urllib.parse.urlparse(self.path)
        length = int(self.headers.get("Content-Length", "0") or 0)
        body = self.rfile.read(length).decode("utf-8", errors="ignore")
        params = urllib.parse.parse_qs(body)
        if parsed.path in ("/login", "/username"):
            ign = params.get("ign", params.get("username", ["Dragonmil65"]))[0].strip() or "Dragonmil65"
            self.send_response(302)
            self.send_header("Set-Cookie", f"tz_preview_user={urllib.parse.quote(ign)}; Path=/")
            self.send_header("Location", "/tienda")
            self.end_headers()
            return
        self.send_html(json.dumps({"ok": True}), status=200)


class ReusableTCPServer(socketserver.ThreadingMixIn, http.server.HTTPServer):
    allow_reuse_address = True
    daemon_threads = True


if __name__ == "__main__":
    print(f"⚡ ThunderMC Tebex Preview activo en http://localhost:{PORT}")
    print(f"   Inicio:  http://localhost:{PORT}/")
    print(f"   Tienda:  http://localhost:{PORT}/tienda")
    print(f"   Visor:   http://localhost:{PORT}/visor-miniaturas/")
    with ReusableTCPServer(("127.0.0.1", PORT), PreviewHandler) as httpd:
        httpd.serve_forever()
