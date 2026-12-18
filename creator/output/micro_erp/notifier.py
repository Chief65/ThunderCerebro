import subprocess
import sys
import time
import xml.sax.saxutils as xml_escape

from core import CURRENCIES, days_remaining, get_status_info, load_subscriptions

# Registered Windows AppID for reliable Toast delivery without MSIX packaging
WINDOWS_APP_ID = r"{1AC14E77-02E7-4E5D-B744-2EB1AE5198B7}\WindowsPowerShell\v1.0\powershell.exe"
CREATE_NO_WINDOW = 0x08000000


def send_windows_toast(title: str, body: str) -> bool:
    """Send a native Windows Toast notification silently via PowerShell WinRT."""
    safe_title = xml_escape.escape(title)
    safe_body = xml_escape.escape(body)

    ps_script = f"""
[Windows.UI.Notifications.ToastNotificationManager, Windows.UI.Notifications, ContentType = WindowsRuntime] | Out-Null
[Windows.Data.Xml.Dom.XmlDocument, Windows.Data.Xml.Dom.XmlDocument, ContentType = WindowsRuntime] | Out-Null
$xml = New-Object Windows.Data.Xml.Dom.XmlDocument
$xml.LoadXml(@"
<toast>
  <visual>
    <binding template="ToastGeneric">
      <text>{safe_title}</text>
      <text>{safe_body}</text>
    </binding>
  </visual>
</toast>
"@)
$toast = [Windows.UI.Notifications.ToastNotification]::new($xml)
[Windows.UI.Notifications.ToastNotificationManager]::CreateToastNotifier('{WINDOWS_APP_ID}').Show($toast)
"""
    try:
        res = subprocess.run(
            ["powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-Command", ps_script],
            creationflags=CREATE_NO_WINDOW,
            capture_output=True,
            text=True,
            timeout=10,
        )
        return res.returncode == 0
    except (OSError, subprocess.SubprocessError):
        return False


def check_and_notify(force_test: bool = False) -> int:
    """Check subscriptions in red state (<= 5 days) and send Windows notifications."""
    items = load_subscriptions()
    red_items = [
        (sub, days_remaining(sub.get("renewal_date", "")))
        for sub in items
        if days_remaining(sub.get("renewal_date", "")) <= 5
    ]

    if not red_items:
        if force_test:
            send_windows_toast(
                "ThunderERP — Prueba de Alerta",
                "Las notificaciones de Windows están activas y funcionando correctamente.",
            )
            return 1
        return 0

    sent = 0
    for sub, days in red_items[:4]:
        st = get_status_info(days)
        curr_sym = CURRENCIES.get(sub.get("currency", "EUR"), "€")
        price_str = f"{float(sub.get('price', 0.0)):.2f} {curr_sym}"
        title = f"Pago próximo: {sub.get('name', 'Suscripción')}"
        body = f"{st['label']} ({sub.get('renewal_date', '')}) — {price_str}"
        if send_windows_toast(title, body):
            sent += 1

    if len(red_items) > 4:
        extra = len(red_items) - 4
        send_windows_toast(
            "ThunderERP — Más alertas pendientes",
            f"Hay {extra} suscripción(es) adicional(es) en alerta roja (≤ 5 días).",
        )

    return sent


if __name__ == "__main__":
    if "--startup" in sys.argv:
        time.sleep(6)
    check_and_notify(force_test=False)
