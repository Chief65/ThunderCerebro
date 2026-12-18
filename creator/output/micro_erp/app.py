import ctypes
import tkinter as tk
from tkinter import messagebox, ttk
from datetime import date, timedelta
from typing import Any


def _enable_windows_dpi_awareness() -> None:
    """Ensure crisp native text rendering on Windows High-DPI displays."""
    try:
        ctypes.windll.shcore.SetProcessDpiAwareness(1)
    except Exception:
        try:
            ctypes.windll.user32.SetProcessDPIAware()
        except Exception:
            pass

from core import (
    CURRENCIES,
    CYCLES,
    ICON_PATH,
    advance_renewal_date,
    days_remaining,
    get_status_info,
    load_subscriptions,
    monthly_equivalent,
    new_subscription_record,
    parse_date,
    save_subscriptions,
)
from notifier import check_and_notify

# Notion Light Mode + ThunderMC Yellow Palette
BG_MAIN = "#FFFFFF"
BG_SURFACE = "#F7F7F5"
BG_HOVER = "#F1F1EF"
BORDER = "#E9E9E7"
TEXT_PRIMARY = "#37352F"
TEXT_MUTED = "#787774"
THUNDER_YELLOW = "#FEEB00"
THUNDER_YELLOW_HOVER = "#E6D400"
THUNDER_BORDER = "#D4C200"
THUNDER_TEXT = "#1F1E1B"
DANGER_TEXT = "#C93B3B"


class SubscriptionModal(tk.Toplevel):
    """Modal dialog for creating or editing a subscription."""

    def __init__(
        self,
        parent: tk.Tk,
        on_save: Any,
        existing: dict[str, Any] | None = None,
    ) -> None:
        super().__init__(parent)
        self.on_save = on_save
        self.existing = existing

        self.title("Editar Suscripción" if existing else "Nueva Suscripción")
        self.configure(bg=BG_MAIN)
        self.resizable(False, False)
        self.transient(parent)
        self.grab_set()

        if ICON_PATH.exists():
            try:
                self.iconbitmap(str(ICON_PATH))
            except tk.TclError:
                pass

        self._build_ui()
        self._center_on_parent(parent)

        self.bind("<Escape>", lambda _e: self.destroy())
        self.bind("<Return>", lambda _e: self._submit())

    def _center_on_parent(self, parent: tk.Tk) -> None:
        self.update_idletasks()
        w, h = 440, 445
        px = parent.winfo_rootx() + (parent.winfo_width() - w) // 2
        py = parent.winfo_rooty() + (parent.winfo_height() - h) // 2
        self.geometry(f"{w}x{h}+{max(px, 40)}+{max(py, 40)}")

    def _build_ui(self) -> None:
        container = tk.Frame(self, bg=BG_MAIN, padx=24, pady=20)
        container.pack(fill="both", expand=True)

        header = "Editar Suscripción" if self.existing else "Nueva Suscripción"
        tk.Label(
            container,
            text=header,
            font=("Segoe UI", 15, "bold"),
            fg=TEXT_PRIMARY,
            bg=BG_MAIN,
            anchor="w",
        ).pack(fill="x", pady=(0, 14))

        # Name
        self._field_label(container, "Nombre de la suscripción *")
        self.name_var = tk.StringVar(value=self.existing.get("name", "") if self.existing else "")
        name_entry = self._styled_entry(container, self.name_var)
        name_entry.pack(fill="x", pady=(4, 12))
        name_entry.focus_set()

        # Price + Currency + Cycle row
        row = tk.Frame(container, bg=BG_MAIN)
        row.pack(fill="x", pady=(0, 12))

        col_price = tk.Frame(row, bg=BG_MAIN)
        col_price.pack(side="left", fill="x", expand=True, padx=(0, 8))
        self._field_label(col_price, "Precio *")
        self.price_var = tk.StringVar(
            value=f"{self.existing['price']:.2f}" if self.existing else ""
        )
        self._styled_entry(col_price, self.price_var).pack(fill="x", pady=(4, 0))

        col_curr = tk.Frame(row, bg=BG_MAIN)
        col_curr.pack(side="left", padx=(0, 8))
        self._field_label(col_curr, "Moneda")
        self.currency_var = tk.StringVar(
            value=self.existing.get("currency", "EUR") if self.existing else "EUR"
        )
        curr_combo = ttk.Combobox(
            col_curr,
            textvariable=self.currency_var,
            values=list(CURRENCIES.keys()),
            state="readonly",
            width=6,
            font=("Segoe UI", 10),
        )
        curr_combo.pack(pady=(4, 0), ipady=3)

        col_cycle = tk.Frame(row, bg=BG_MAIN)
        col_cycle.pack(side="left")
        self._field_label(col_cycle, "Ciclo")
        self.cycle_var = tk.StringVar(
            value=self.existing.get("cycle", "Mensual") if self.existing else "Mensual"
        )
        cycle_combo = ttk.Combobox(
            col_cycle,
            textvariable=self.cycle_var,
            values=CYCLES,
            state="readonly",
            width=11,
            font=("Segoe UI", 10),
        )
        cycle_combo.pack(pady=(4, 0), ipady=3)

        # Renewal Date + quick presets
        self._field_label(container, "Próxima fecha de renovación (YYYY-MM-DD) *")
        default_date = (
            self.existing.get("renewal_date", "")
            if self.existing
            else (date.today() + timedelta(days=30)).strftime("%Y-%m-%d")
        )
        self.date_var = tk.StringVar(value=default_date)
        self._styled_entry(container, self.date_var).pack(fill="x", pady=(4, 6))

        presets = tk.Frame(container, bg=BG_MAIN)
        presets.pack(fill="x", pady=(0, 12))
        for label, delta_days in [("Hoy", 0), ("+3 días", 3), ("+7 días", 7), ("+1 mes", 30), ("+1 año", 365)]:
            btn = tk.Button(
                presets,
                text=label,
                font=("Segoe UI", 8),
                fg=TEXT_MUTED,
                bg=BG_SURFACE,
                activebackground=BG_HOVER,
                relief="flat",
                bd=0,
                padx=8,
                pady=3,
                cursor="hand2",
                command=lambda d=delta_days: self.date_var.set(
                    (date.today() + timedelta(days=d)).strftime("%Y-%m-%d")
                ),
            )
            btn.pack(side="left", padx=(0, 6))

        # Notes
        self._field_label(container, "Categoría o notas (opcional)")
        self.notes_var = tk.StringVar(value=self.existing.get("notes", "") if self.existing else "")
        self._styled_entry(container, self.notes_var).pack(fill="x", pady=(4, 18))

        # Footer buttons
        footer = tk.Frame(container, bg=BG_MAIN)
        footer.pack(fill="x")

        cancel_btn = tk.Button(
            footer,
            text="Cancelar",
            font=("Segoe UI", 10),
            fg=TEXT_MUTED,
            bg=BG_SURFACE,
            activebackground=BG_HOVER,
            relief="flat",
            bd=0,
            padx=14,
            pady=7,
            cursor="hand2",
            command=self.destroy,
        )
        cancel_btn.pack(side="right", padx=(8, 0))

        save_btn = tk.Button(
            footer,
            text="Guardar",
            font=("Segoe UI", 10, "bold"),
            fg=THUNDER_TEXT,
            bg=THUNDER_YELLOW,
            activebackground=THUNDER_YELLOW_HOVER,
            activeforeground=THUNDER_TEXT,
            relief="flat",
            bd=0,
            padx=18,
            pady=7,
            cursor="hand2",
            command=self._submit,
        )
        save_btn.pack(side="right")

    def _field_label(self, parent: tk.Widget, text: str) -> None:
        tk.Label(
            parent,
            text=text,
            font=("Segoe UI", 9, "bold"),
            fg=TEXT_MUTED,
            bg=BG_MAIN,
            anchor="w",
        ).pack(fill="x")

    def _styled_entry(self, parent: tk.Widget, var: tk.StringVar) -> tk.Entry:
        return tk.Entry(
            parent,
            textvariable=var,
            font=("Segoe UI", 10),
            fg=TEXT_PRIMARY,
            bg=BG_SURFACE,
            insertbackground=TEXT_PRIMARY,
            relief="flat",
            highlightthickness=1,
            highlightbackground=BORDER,
            highlightcolor=THUNDER_BORDER,
        )

    def _submit(self) -> None:
        name = self.name_var.get().strip()
        if not name:
            messagebox.showwarning("Campo requerido", "Introduce el nombre de la suscripción.", parent=self)
            return

        raw_price = self.price_var.get().strip().replace(",", ".")
        try:
            price = float(raw_price)
            if price < 0:
                raise ValueError
        except ValueError:
            messagebox.showwarning("Precio inválido", "Introduce un importe numérico válido (ej. 14.99).", parent=self)
            return

        raw_date = self.date_var.get().strip()
        try:
            parse_date(raw_date)
        except ValueError:
            messagebox.showwarning("Fecha inválida", "Usa el formato YYYY-MM-DD (ej. 2026-12-25).", parent=self)
            return

        record = new_subscription_record(
            name=name,
            price=price,
            currency=self.currency_var.get(),
            renewal_date=raw_date,
            cycle=self.cycle_var.get(),
            notes=self.notes_var.get(),
        )
        if self.existing:
            record["id"] = self.existing["id"]

        self.on_save(record, is_edit=bool(self.existing))
        self.destroy()


class ThunderERPApp(tk.Tk):
    """Main Notion-inspired Micro-ERP desktop window."""

    def __init__(self) -> None:
        super().__init__()
        self.title("ThunderERP — Suscripciones")
        self.configure(bg=BG_MAIN)
        self.minsize(880, 560)
        self.geometry("980x640")

        if ICON_PATH.exists():
            try:
                self.iconbitmap(str(ICON_PATH))
            except tk.TclError:
                pass

        self.subscriptions: list[dict[str, Any]] = []
        self.active_filter = tk.StringVar(value="all")
        self.search_var = tk.StringVar(value="")
        self.search_var.trace_add("write", lambda *_: self._render_list())

        self._build_layout()
        self._reload_data()

    def _build_layout(self) -> None:
        # Outer wrapper with Notion-style generous margins
        wrapper = tk.Frame(self, bg=BG_MAIN, padx=32, pady=24)
        wrapper.pack(fill="both", expand=True)

        # Header
        header = tk.Frame(wrapper, bg=BG_MAIN)
        header.pack(fill="x", pady=(0, 18))

        title_block = tk.Frame(header, bg=BG_MAIN)
        title_block.pack(side="left", fill="x", expand=True)

        tk.Label(
            title_block,
            text="ThunderERP",
            font=("Segoe UI", 22, "bold"),
            fg=TEXT_PRIMARY,
            bg=BG_MAIN,
            anchor="w",
        ).pack(fill="x")

        tk.Label(
            title_block,
            text="Control de suscripciones y próximos cobros",
            font=("Segoe UI", 10),
            fg=TEXT_MUTED,
            bg=BG_MAIN,
            anchor="w",
        ).pack(fill="x")

        actions_block = tk.Frame(header, bg=BG_MAIN)
        actions_block.pack(side="right", anchor="center")

        notify_btn = tk.Button(
            actions_block,
            text="Probar alerta",
            font=("Segoe UI", 9),
            fg=TEXT_PRIMARY,
            bg=BG_SURFACE,
            activebackground=BG_HOVER,
            relief="flat",
            bd=0,
            padx=12,
            pady=8,
            cursor="hand2",
            command=self._test_notifications,
        )
        notify_btn.pack(side="left", padx=(0, 8))

        add_btn = tk.Button(
            actions_block,
            text="+ Nueva Suscripción",
            font=("Segoe UI", 10, "bold"),
            fg=THUNDER_TEXT,
            bg=THUNDER_YELLOW,
            activebackground=THUNDER_YELLOW_HOVER,
            activeforeground=THUNDER_TEXT,
            relief="flat",
            bd=0,
            padx=16,
            pady=8,
            cursor="hand2",
            command=self._open_add_modal,
        )
        add_btn.pack(side="left")

        # KPI Summary Strip
        kpi_row = tk.Frame(wrapper, bg=BG_MAIN)
        kpi_row.pack(fill="x", pady=(0, 18))

        self.kpi_monthly = self._create_kpi_card(kpi_row, "GASTO MENSUAL EST.", "0.00 €", TEXT_PRIMARY)
        self.kpi_monthly.pack(side="left", fill="x", expand=True, padx=(0, 10))

        self.kpi_total = self._create_kpi_card(kpi_row, "SUSCRIPCIONES ACTIVAS", "0", TEXT_PRIMARY)
        self.kpi_total.pack(side="left", fill="x", expand=True, padx=(0, 10))

        self.kpi_red = self._create_kpi_card(kpi_row, "EN ALERTA ROJA (≤ 5 DÍAS)", "0", "#C93B3B")
        self.kpi_red.pack(side="left", fill="x", expand=True)

        # Filter & Search Bar
        toolbar = tk.Frame(wrapper, bg=BG_MAIN)
        toolbar.pack(fill="x", pady=(0, 10))

        self.filter_buttons: dict[str, tk.Button] = {}
        filters = [
            ("all", "Todas"),
            ("red", "Rojas (≤5d)"),
            ("yellow", "Amarillas (6-10d)"),
            ("green", "Verdes (>10d)"),
        ]
        for key, label in filters:
            btn = tk.Button(
                toolbar,
                text=label,
                font=("Segoe UI", 9),
                relief="flat",
                bd=0,
                padx=10,
                pady=5,
                cursor="hand2",
                command=lambda k=key: self._set_filter(k),
            )
            btn.pack(side="left", padx=(0, 6))
            self.filter_buttons[key] = btn

        search_wrap = tk.Frame(toolbar, bg=BG_SURFACE, highlightthickness=1, highlightbackground=BORDER)
        search_wrap.pack(side="right")
        tk.Label(search_wrap, text="Buscar:", font=("Segoe UI", 9), fg=TEXT_MUTED, bg=BG_SURFACE, padx=8).pack(side="left")
        tk.Entry(
            search_wrap,
            textvariable=self.search_var,
            font=("Segoe UI", 9),
            fg=TEXT_PRIMARY,
            bg=BG_SURFACE,
            relief="flat",
            width=22,
        ).pack(side="left", pady=4, padx=(0, 8))

        self._update_filter_styles()

        # Table Header
        table_header = tk.Frame(wrapper, bg=BG_SURFACE, highlightthickness=1, highlightbackground=BORDER, pady=8, padx=12)
        table_header.pack(fill="x")

        cols = [
            ("ESTADO", 18),
            ("SUSCRIPCIÓN", 28),
            ("CICLO", 12),
            ("RENOVACIÓN", 14),
            ("PRECIO", 12),
            ("ACCIONES", 18),
        ]
        for text, width in cols:
            tk.Label(
                table_header,
                text=text,
                font=("Segoe UI", 8, "bold"),
                fg=TEXT_MUTED,
                bg=BG_SURFACE,
                width=width,
                anchor="w",
            ).pack(side="left")

        # Scrollable List Area
        list_outer = tk.Frame(wrapper, bg=BG_MAIN, highlightthickness=1, highlightbackground=BORDER)
        list_outer.pack(fill="both", expand=True)

        self.canvas = tk.Canvas(list_outer, bg=BG_MAIN, highlightthickness=0, bd=0)
        scrollbar = ttk.Scrollbar(list_outer, orient="vertical", command=self.canvas.yview)
        self.list_frame = tk.Frame(self.canvas, bg=BG_MAIN)

        self.list_frame.bind(
            "<Configure>",
            lambda _e: self.canvas.configure(scrollregion=self.canvas.bbox("all")),
        )
        self.canvas_window = self.canvas.create_window((0, 0), window=self.list_frame, anchor="nw")
        self.canvas.bind(
            "<Configure>",
            lambda e: self.canvas.itemconfig(self.canvas_window, width=e.width),
        )
        self.canvas.configure(yscrollcommand=scrollbar.set)

        self.canvas.pack(side="left", fill="both", expand=True)
        scrollbar.pack(side="right", fill="y")

        self.canvas.bind_all("<MouseWheel>", self._on_mousewheel)

    def _on_mousewheel(self, event: tk.Event) -> None:
        self.canvas.yview_scroll(int(-1 * (event.delta / 120)), "units")

    def _create_kpi_card(self, parent: tk.Widget, title: str, value: str, value_color: str) -> tk.Frame:
        card = tk.Frame(
            parent,
            bg=BG_SURFACE,
            highlightthickness=1,
            highlightbackground=BORDER,
            padx=16,
            pady=12,
        )
        tk.Label(
            card,
            text=title,
            font=("Segoe UI", 8, "bold"),
            fg=TEXT_MUTED,
            bg=BG_SURFACE,
            anchor="w",
        ).pack(fill="x")
        val_lbl = tk.Label(
            card,
            text=value,
            font=("Segoe UI", 16, "bold"),
            fg=value_color,
            bg=BG_SURFACE,
            anchor="w",
        )
        val_lbl.pack(fill="x", pady=(4, 0))
        card.value_label = val_lbl  # type: ignore[attr-defined]
        return card

    def _set_filter(self, key: str) -> None:
        self.active_filter.set(key)
        self._update_filter_styles()
        self._render_list()

    def _update_filter_styles(self) -> None:
        current = self.active_filter.get()
        for key, btn in self.filter_buttons.items():
            if key == current:
                btn.configure(bg=THUNDER_YELLOW, fg=THUNDER_TEXT, font=("Segoe UI", 9, "bold"))
            else:
                btn.configure(bg=BG_SURFACE, fg=TEXT_MUTED, font=("Segoe UI", 9))

    def _reload_data(self) -> None:
        self.subscriptions = load_subscriptions()
        self._update_kpis()
        self._render_list()

    def _update_kpis(self) -> None:
        totals_by_curr: dict[str, float] = {}
        red_count = 0

        for sub in self.subscriptions:
            curr = sub.get("currency", "EUR")
            totals_by_curr[curr] = totals_by_curr.get(curr, 0.0) + monthly_equivalent(
                float(sub.get("price", 0.0)), sub.get("cycle", "Mensual")
            )
            if days_remaining(sub.get("renewal_date", "")) <= 5:
                red_count += 1

        if not totals_by_curr:
            monthly_text = "0.00 €"
        else:
            parts = [f"{val:.2f} {CURRENCIES.get(curr, curr)}" for curr, val in totals_by_curr.items()]
            monthly_text = "  +  ".join(parts)

        self.kpi_monthly.value_label.configure(text=monthly_text)  # type: ignore[attr-defined]
        self.kpi_total.value_label.configure(text=str(len(self.subscriptions)))  # type: ignore[attr-defined]
        self.kpi_red.value_label.configure(text=str(red_count))  # type: ignore[attr-defined]

    def _render_list(self) -> None:
        for child in self.list_frame.winfo_children():
            child.destroy()

        flt = self.active_filter.get()
        query = self.search_var.get().strip().lower()

        filtered: list[dict[str, Any]] = []
        for sub in self.subscriptions:
            days = days_remaining(sub.get("renewal_date", ""))
            status = get_status_info(days)
            if flt != "all" and status["level"] != flt:
                continue
            if query and query not in sub.get("name", "").lower() and query not in sub.get("notes", "").lower():
                continue
            filtered.append(sub)

        if not filtered:
            msg = (
                "No hay suscripciones registradas aún.\nPulsa '+ Nueva Suscripción' para añadir la primera."
                if not self.subscriptions
                else "No hay suscripciones que coincidan con el filtro actual."
            )
            tk.Label(
                self.list_frame,
                text=msg,
                font=("Segoe UI", 10),
                fg=TEXT_MUTED,
                bg=BG_MAIN,
                pady=48,
                justify="center",
            ).pack(fill="both", expand=True)
            return

        for sub in filtered:
            self._render_row(sub)

    def _render_row(self, sub: dict[str, Any]) -> None:
        days = days_remaining(sub.get("renewal_date", ""))
        st = get_status_info(days)
        curr_sym = CURRENCIES.get(sub.get("currency", "EUR"), "€")

        row = tk.Frame(self.list_frame, bg=BG_MAIN)
        row.pack(fill="x")

        # Left color accent bar (Green / Yellow / Red)
        accent = tk.Frame(row, bg=st["row_accent"], width=5)
        accent.pack(side="left", fill="y")

        content = tk.Frame(row, bg=BG_MAIN, padx=10, pady=10)
        content.pack(side="left", fill="x", expand=True)

        # Status Badge
        badge_wrap = tk.Frame(content, bg=BG_MAIN, width=148)
        badge_wrap.pack(side="left")
        badge_wrap.pack_propagate(False)
        badge = tk.Label(
            badge_wrap,
            text=f"● {st['label']}",
            font=("Segoe UI", 8, "bold"),
            fg=st["badge_fg"],
            bg=st["badge_bg"],
            padx=8,
            pady=3,
        )
        badge.pack(side="left", anchor="w")

        # Name + Notes
        name_wrap = tk.Frame(content, bg=BG_MAIN, width=230)
        name_wrap.pack(side="left")
        name_wrap.pack_propagate(False)
        tk.Label(
            name_wrap,
            text=sub.get("name", ""),
            font=("Segoe UI", 10, "bold"),
            fg=TEXT_PRIMARY,
            bg=BG_MAIN,
            anchor="w",
        ).pack(fill="x")
        if sub.get("notes"):
            tk.Label(
                name_wrap,
                text=sub["notes"],
                font=("Segoe UI", 8),
                fg=TEXT_MUTED,
                bg=BG_MAIN,
                anchor="w",
            ).pack(fill="x")

        # Cycle
        tk.Label(
            content,
            text=sub.get("cycle", "Mensual"),
            font=("Segoe UI", 9),
            fg=TEXT_MUTED,
            bg=BG_MAIN,
            width=12,
            anchor="w",
        ).pack(side="left")

        # Renewal Date
        tk.Label(
            content,
            text=sub.get("renewal_date", ""),
            font=("Segoe UI", 9),
            fg=TEXT_PRIMARY,
            bg=BG_MAIN,
            width=14,
            anchor="w",
        ).pack(side="left")

        # Price
        tk.Label(
            content,
            text=f"{float(sub.get('price', 0.0)):.2f} {curr_sym}",
            font=("Segoe UI", 10, "bold"),
            fg=TEXT_PRIMARY,
            bg=BG_MAIN,
            width=12,
            anchor="w",
        ).pack(side="left")

        # Action Buttons
        actions = tk.Frame(content, bg=BG_MAIN)
        actions.pack(side="right")

        renew_btn = tk.Button(
            actions,
            text="✓ Renovar",
            font=("Segoe UI", 8, "bold"),
            fg="#1C582B",
            bg="#DBEDDB",
            activebackground="#C8E4C8",
            relief="flat",
            bd=0,
            padx=8,
            pady=4,
            cursor="hand2",
            command=lambda s=sub: self._renew_subscription(s),
        )
        renew_btn.pack(side="left", padx=(0, 4))

        edit_btn = tk.Button(
            actions,
            text="Editar",
            font=("Segoe UI", 8),
            fg=TEXT_PRIMARY,
            bg=BG_SURFACE,
            activebackground=BG_HOVER,
            relief="flat",
            bd=0,
            padx=8,
            pady=4,
            cursor="hand2",
            command=lambda s=sub: self._open_edit_modal(s),
        )
        edit_btn.pack(side="left", padx=(0, 4))

        del_btn = tk.Button(
            actions,
            text="Eliminar",
            font=("Segoe UI", 8),
            fg=DANGER_TEXT,
            bg=BG_SURFACE,
            activebackground="#FFE2DD",
            relief="flat",
            bd=0,
            padx=8,
            pady=4,
            cursor="hand2",
            command=lambda s=sub: self._delete_subscription(s),
        )
        del_btn.pack(side="left")

        # Subtle bottom divider
        tk.Frame(self.list_frame, bg=BORDER, height=1).pack(fill="x")

    def _open_add_modal(self) -> None:
        SubscriptionModal(self, on_save=self._save_record, existing=None)

    def _open_edit_modal(self, sub: dict[str, Any]) -> None:
        SubscriptionModal(self, on_save=self._save_record, existing=sub)

    def _save_record(self, record: dict[str, Any], is_edit: bool) -> None:
        items = load_subscriptions()
        if is_edit:
            items = [record if item.get("id") == record["id"] else item for item in items]
        else:
            items.append(record)
        save_subscriptions(items)
        self._reload_data()

    def _renew_subscription(self, sub: dict[str, Any]) -> None:
        items = load_subscriptions()
        for item in items:
            if item.get("id") == sub["id"]:
                item["renewal_date"] = advance_renewal_date(
                    item["renewal_date"], item.get("cycle", "Mensual")
                )
                break
        save_subscriptions(items)
        self._reload_data()

    def _delete_subscription(self, sub: dict[str, Any]) -> None:
        confirm = messagebox.askyesno(
            "Eliminar suscripción",
            f"¿Eliminar '{sub.get('name', '')}'?",
            parent=self,
        )
        if not confirm:
            return
        items = [item for item in load_subscriptions() if item.get("id") != sub["id"]]
        save_subscriptions(items)
        self._reload_data()

    def _test_notifications(self) -> None:
        sent = check_and_notify(force_test=False)
        if sent == 0:
            messagebox.showinfo(
                "Sin alertas rojas",
                "No hay suscripciones a 5 días o menos. Se enviará una notificación de prueba.",
                parent=self,
            )
            check_and_notify(force_test=True)


if __name__ == "__main__":
    _enable_windows_dpi_awareness()
    app = ThunderERPApp()
    app.mainloop()
