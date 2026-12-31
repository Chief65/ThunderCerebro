#!/usr/bin/env python3
"""Arranque directo de ThunderHub (local o servidor Python)."""
import uvicorn
from app import config

if __name__ == "__main__":
    uvicorn.run(
        "app.main:app",
        host=config.HOST,
        port=config.PORT,
        proxy_headers=True,
        forwarded_allow_ips="*",
    )
