import calendar
import json
import uuid
from datetime import date, datetime, timedelta
from pathlib import Path
from typing import Any

BASE_DIR = Path(__file__).resolve().parent
DATA_DIR = BASE_DIR / "data"
DATA_FILE = DATA_DIR / "subscriptions.json"
ASSETS_DIR = BASE_DIR / "assets"
ICON_PATH = ASSETS_DIR / "icon.ico"

CYCLES = ["Mensual", "Anual", "Trimestral", "Semanal"]
CURRENCIES = {"EUR": "€", "USD": "$"}


def ensure_data_file() -> None:
    """Create the data directory and empty subscriptions file if missing."""
    DATA_DIR.mkdir(parents=True, exist_ok=True)
    if not DATA_FILE.exists():
        DATA_FILE.write_text("[]", encoding="utf-8")


def load_subscriptions() -> list[dict[str, Any]]:
    """Load all subscriptions sorted by nearest renewal date."""
    ensure_data_file()
    try:
        raw = json.loads(DATA_FILE.read_text(encoding="utf-8"))
        if not isinstance(raw, list):
            return []
    except (json.JSONDecodeError, OSError):
        return []

    return sorted(raw, key=lambda item: days_remaining(item.get("renewal_date", "")))


def save_subscriptions(items: list[dict[str, Any]]) -> None:
    """Persist subscriptions list to JSON."""
    ensure_data_file()
    DATA_FILE.write_text(
        json.dumps(items, indent=2, ensure_ascii=False),
        encoding="utf-8",
    )


def parse_date(date_str: str) -> date:
    """Parse YYYY-MM-DD date string."""
    return datetime.strptime(date_str.strip(), "%Y-%m-%d").date()


def days_remaining(date_str: str, today: date | None = None) -> int:
    """Return signed number of days until renewal_date."""
    ref = today or date.today()
    try:
        target = parse_date(date_str)
    except ValueError:
        return 9999
    return (target - ref).days


def get_status_info(days: int) -> dict[str, str]:
    """Return Notion-inspired status level, label, and colors for green/yellow/red."""
    if days <= 5:
        if days < 0:
            label = f"Vencida ({abs(days)}d)"
        elif days == 0:
            label = "Vence hoy"
        elif days == 1:
            label = "Queda 1 día"
        else:
            label = f"Quedan {days} días"
        return {
            "level": "red",
            "label": label,
            "badge_bg": "#FFE2DD",
            "badge_fg": "#931D12",
            "dot": "#E03E3E",
            "row_accent": "#E03E3E",
        }
    if days <= 10:
        return {
            "level": "yellow",
            "label": f"Quedan {days} días",
            "badge_bg": "#FDECC8",
            "badge_fg": "#7A5200",
            "dot": "#DFAB01",
            "row_accent": "#DFAB01",
        }
    return {
        "level": "green",
        "label": f"Quedan {days} días",
        "badge_bg": "#DBEDDB",
        "badge_fg": "#1C582B",
        "dot": "#0F7B6C",
        "row_accent": "#0F7B6C",
    }


def _add_months(src: date, months: int) -> date:
    """Add months while clamping to valid end-of-month day."""
    month_idx = src.month - 1 + months
    year = src.year + month_idx // 12
    month = month_idx % 12 + 1
    last_day = calendar.monthrange(year, month)[1]
    return date(year, month, min(src.day, last_day))


def advance_renewal_date(date_str: str, cycle: str) -> str:
    """Advance renewal date by one billing cycle until it is in the future or next period."""
    current = parse_date(date_str)
    if cycle == "Semanal":
        nxt = current + timedelta(days=7)
    elif cycle == "Trimestral":
        nxt = _add_months(current, 3)
    elif cycle == "Anual":
        nxt = _add_months(current, 12)
    else:
        nxt = _add_months(current, 1)
    return nxt.strftime("%Y-%m-%d")


def monthly_equivalent(price: float, cycle: str) -> float:
    """Normalize a subscription price to its monthly cost."""
    if cycle == "Anual":
        return price / 12.0
    if cycle == "Trimestral":
        return price / 3.0
    if cycle == "Semanal":
        return price * 4.33
    return price


def new_subscription_record(
    name: str,
    price: float,
    currency: str,
    renewal_date: str,
    cycle: str,
    notes: str = "",
) -> dict[str, Any]:
    """Create a normalized subscription dictionary."""
    return {
        "id": str(uuid.uuid4()),
        "name": name.strip(),
        "price": round(float(price), 2),
        "currency": currency if currency in CURRENCIES else "EUR",
        "renewal_date": parse_date(renewal_date).strftime("%Y-%m-%d"),
        "cycle": cycle if cycle in CYCLES else "Mensual",
        "notes": notes.strip(),
    }
