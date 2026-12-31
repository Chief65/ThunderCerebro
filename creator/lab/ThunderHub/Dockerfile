FROM python:3.11-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    THUNDERHUB_HOST=0.0.0.0 \
    THUNDERHUB_PORT=8080 \
    THUNDERHUB_DATA_DIR=/app/data

WORKDIR /app

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY app ./app
COPY static ./static
COPY run_local.py ./run_local.py

RUN mkdir -p /app/data && useradd -m -u 1000 thunder && chown -R thunder:thunder /app
USER thunder

EXPOSE 8080
VOLUME ["/app/data"]

CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8080", "--proxy-headers", "--forwarded-allow-ips", "*"]
