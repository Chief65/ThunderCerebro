"""
ThunderRemote - Diagnostico y Pruebas en Vivo de Wake-on-LAN (WOL)
Permite inspeccionar la configuracion del adaptador Ethernet y probar la recepcion
de Magic Packets en UDP 7/9 sin apagar el PC.
"""

import ipaddress
import json
import select
import socket
import subprocess
import time
from typing import Dict, List, Optional


def _calc_broadcast(ip_str: str, prefix_len: int) -> str:
    try:
        net = ipaddress.IPv4Network(f"{ip_str}/{prefix_len}", strict=False)
        return str(net.broadcast_address)
    except Exception:
        return "255.255.255.255"


def _format_mac(mac: str) -> str:
    clean = "".join(c for c in (mac or "") if c.isalnum()).upper()
    if len(clean) == 12:
        return ":".join(clean[i : i + 2] for i in range(0, 12, 2))
    return mac or ""


def get_wol_status() -> Dict:
    """Recopila estado real de Ethernet, registro WOL, powercfg y Fast Startup."""
    ps_script = r"""
$ErrorActionPreference = 'SilentlyContinue'
$eth = Get-NetAdapter | Where-Object { $_.Name -eq 'Ethernet' -or ($_.InterfaceDescription -notmatch 'Wi-Fi|Wireless|Bluetooth|Virtual|Loopback|Tailscale' -and $_.Status -eq 'Up') } | Select-Object -First 1
if (-not $eth) {
    $eth = Get-NetAdapter | Where-Object { $_.InterfaceDescription -notmatch 'Wi-Fi|Wireless|Bluetooth|Virtual|Loopback|Tailscale' } | Select-Object -First 1
}

$ipObj = $null
$profile = $null
if ($eth) {
    $ipObj = Get-NetIPAddress -InterfaceIndex $eth.ifIndex -AddressFamily IPv4 | Select-Object -First 1
    $profile = Get-NetConnectionProfile -InterfaceIndex $eth.ifIndex | Select-Object -First 1
}

$regProps = $null
if ($eth) {
    $regProps = Get-ChildItem "HKLM:\SYSTEM\CurrentControlSet\Control\Class\{4d36e972-e325-11ce-bfc1-08002be10318}" | ForEach-Object {
        $p = Get-ItemProperty $_.PSPath
        if ($p.NetCfgInstanceId -eq $eth.InterfaceGuid -or $p.DriverDesc -eq $eth.InterfaceDescription) {
            [PSCustomObject]@{
                WakeOnMagicPacket = $p.'*WakeOnMagicPacket'
                WakeOnPattern     = $p.'*WakeOnPattern'
                ShutdownWake      = $p.ShutdownWake
                EEE               = $p.'*EEE'
                PnPCapabilities   = $p.PnPCapabilities
            }
        }
    } | Select-Object -First 1
}

$hiber = (Get-ItemProperty -Path "HKLM:\SYSTEM\CurrentControlSet\Control\Session Manager\Power" -Name "HiberbootEnabled").HiberbootEnabled
$wakeArmed = (powercfg /devicequery wake_armed) -join "`n"
$powerA = (powercfg /a) -join "`n"

[PSCustomObject]@{
    name        = $eth.Name
    desc        = $eth.InterfaceDescription
    status      = [string]$eth.Status
    mac         = $eth.MacAddress
    link_speed  = $eth.LinkSpeed
    driver_ver  = $eth.DriverVersion
    ip          = $ipObj.IPAddress
    prefix      = $ipObj.PrefixLength
    net_name    = $profile.Name
    net_cat     = [string]$profile.NetworkCategory
    hiberboot   = $hiber
    wake_armed  = $wakeArmed
    power_a     = $powerA
    reg         = $regProps
} | ConvertTo-Json -Depth 4
"""
    try:
        proc = subprocess.run(
            ["powershell", "-NoProfile", "-Command", ps_script],
            capture_output=True,
            text=True,
            timeout=10,
            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
        )
        raw = (proc.stdout or "").strip()
        data = json.loads(raw) if raw else {}
    except Exception as exc:
        return {"ok": False, "error": f"No se pudo consultar el adaptador: {exc}"}

    mac_fmt = _format_mac(data.get("mac", ""))
    ip_addr = data.get("ip") or ""
    prefix = int(data.get("prefix") or 24)
    broadcast = _calc_broadcast(ip_addr, prefix) if ip_addr else "255.255.255.255"
    desc = data.get("desc") or "Desconocido"
    status = data.get("status") or "Desconocido"
    net_cat = data.get("net_cat") or "Desconocido"
    reg = data.get("reg") or {}

    def _to_int(val, default=-1):
        try:
            if isinstance(val, list):
                val = val[0]
            return int(val)
        except Exception:
            return default

    magic_on = _to_int(reg.get("WakeOnMagicPacket")) == 1
    shutdown_wake_on = _to_int(reg.get("ShutdownWake")) == 1
    eee_off = _to_int(reg.get("EEE")) == 0
    pnp_val = _to_int(reg.get("PnPCapabilities"), default=-1)
    hiberboot_off = _to_int(data.get("hiberboot"), default=-1) == 0

    wake_armed_text = data.get("wake_armed") or ""
    is_armed = (desc != "Desconocido") and (desc.lower() in wake_armed_text.lower())
    power_a_text = data.get("power_a") or ""
    s3_available = "standby (s3)" in power_a_text.lower()

    checks: List[Dict] = [
        {
            "id": "link",
            "label": "Cable Ethernet conectado",
            "state": "ok" if status.lower() == "up" else "fail",
            "detail": f"{status} ({data.get('link_speed') or '-'})",
        },
        {
            "id": "magic",
            "label": "Wake on Magic Packet (Driver)",
            "state": "ok" if magic_on else "fail",
            "detail": "Enabled" if magic_on else "Disabled",
        },
        {
            "id": "shutdown_wake",
            "label": "Shutdown Wake Up (Driver)",
            "state": "ok" if shutdown_wake_on else "warn",
            "detail": "Enabled" if shutdown_wake_on else "Disabled",
        },
        {
            "id": "armed",
            "label": "Adaptador armado (powercfg)",
            "state": "ok" if is_armed else "fail",
            "detail": "Armado en wake_armed" if is_armed else "No aparece en wake_armed",
        },
        {
            "id": "fast_startup",
            "label": "Inicio rapido desactivado",
            "state": "ok" if hiberboot_off else "fail",
            "detail": "Desactivado (Hiberboot=0)" if hiberboot_off else "Activado (bloquea WOL desde apagado)",
        },
        {
            "id": "s3",
            "label": "Suspension S3 disponible",
            "state": "ok" if s3_available else "warn",
            "detail": "Soportada" if s3_available else "No disponible",
        },
        {
            "id": "net_profile",
            "label": "Perfil de red Windows",
            "state": "ok" if net_cat.lower() == "private" else "warn",
            "detail": f"{net_cat} (si es Public, Firewall puede bloquear pruebas en vivo)",
        },
    ]

    os_ready = (
        status.lower() == "up"
        and magic_on
        and is_armed
        and hiberboot_off
    )

    return {
        "ok": True,
        "adapter": {
            "name": data.get("name") or "Ethernet",
            "description": desc,
            "status": status,
            "mac": mac_fmt,
            "ip": ip_addr,
            "broadcast": broadcast,
            "link_speed": data.get("link_speed") or "",
            "driver_version": data.get("driver_ver") or "",
            "network_name": data.get("net_name") or "",
            "network_category": net_cat,
            "pnp_capabilities": pnp_val,
            "eee_disabled": eee_off,
        },
        "checks": checks,
        "os_ready": os_ready,
    }


def _clean_mac_hex(mac: str) -> str:
    return "".join(c for c in (mac or "") if c.isalnum()).lower()


def listen_magic_packet(expected_mac: str, timeout_sec: int = 20) -> Dict:
    """
    Escucha paquetes UDP en puertos 7 y 9 durante timeout_sec segundos
    sin apagar el PC, para confirmar si el Magic Packet llega desde la app/router.
    """
    timeout_sec = max(5, min(30, int(timeout_sec)))
    target_hex = _clean_mac_hex(expected_mac)
    ports = [9, 7]
    sockets = []
    bind_errors = []

    for port in ports:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        try:
            s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
            s.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
            s.bind(("0.0.0.0", port))
            sockets.append((port, s))
        except Exception as exc:
            bind_errors.append(f"UDP {port}: {exc}")
            s.close()

    if not sockets:
        return {
            "ok": False,
            "received": False,
            "error": "No se pudo abrir UDP 7 ni 9: " + "; ".join(bind_errors),
        }

    deadline = time.monotonic() + timeout_sec
    other_packets = 0
    try:
        while True:
            remaining = deadline - time.monotonic()
            if remaining <= 0:
                break
            readable, _, _ = select.select([s for _, s in sockets], [], [], min(0.5, remaining))
            for sock in readable:
                data, addr = sock.recvfrom(4096)
                port = sock.getsockname()[1]
                is_magic = len(data) >= 102 and data[:6] == b"\xff" * 6
                if is_magic:
                    pkt_mac = data[6:12].hex().lower()
                    all_repeat = data[6:102] == bytes.fromhex(pkt_mac) * 16
                    matches_eth = (pkt_mac == target_hex) if target_hex else True
                    return {
                        "ok": True,
                        "received": True,
                        "valid_magic": bool(is_magic and all_repeat),
                        "matches_ethernet_mac": matches_eth,
                        "source_ip": addr[0],
                        "source_port": addr[1],
                        "dest_port": port,
                        "packet_mac": _format_mac(pkt_mac),
                        "expected_mac": _format_mac(target_hex),
                        "bytes": len(data),
                    }
                else:
                    other_packets += 1
    finally:
        for _, s in sockets:
            s.close()

    return {
        "ok": True,
        "received": False,
        "timeout_sec": timeout_sec,
        "listening_ports": [p for p, _ in sockets],
        "bind_errors": bind_errors,
        "other_udp_packets": other_packets,
    }


def send_self_test_wol(mac: str, broadcast_ip: str = "192.168.1.255", port: int = 9) -> Dict:
    """
    Envia un Magic Packet de prueba en la LAN local y comprueba si el sistema
    lo recibe correctamente en el puerto UDP especificado.
    """
    mac_hex = _clean_mac_hex(mac)
    if len(mac_hex) != 12:
        return {"ok": False, "error": f"MAC invalida: {mac}"}

    payload = b"\xff" * 6 + bytes.fromhex(mac_hex) * 16

    listener = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    listener_ok = False
    try:
        listener.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        listener.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
        listener.bind(("0.0.0.0", port))
        listener_ok = True
    except Exception:
        listener.close()

    sender = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        sender.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
        sender.sendto(payload, (broadcast_ip, port))
    except Exception as exc:
        sender.close()
        if listener_ok:
            listener.close()
        return {"ok": False, "error": f"Fallo al enviar UDP broadcast a {broadcast_ip}:{port}: {exc}"}
    finally:
        sender.close()

    loopback_received = False
    source_ip = None
    if listener_ok:
        try:
            r, _, _ = select.select([listener], [], [], 1.5)
            if r:
                data, addr = listener.recvfrom(4096)
                if data == payload:
                    loopback_received = True
                    source_ip = addr[0]
        finally:
            listener.close()

    return {
        "ok": True,
        "sent": True,
        "target_broadcast": f"{broadcast_ip}:{port}",
        "mac": _format_mac(mac_hex),
        "bytes": len(payload),
        "loopback_received": loopback_received,
        "source_ip": source_ip,
    }
