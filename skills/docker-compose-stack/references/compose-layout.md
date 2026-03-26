# Compose Layout

## 1. Core Services
- `mysql`
- `redis`
- `etcd`
- `minio`
- `milvus`
- `java-service`
- `python-service`

Milvus local development commonly needs etcd and MinIO alongside the Milvus container. Model those dependencies explicitly.

## 2. Network and Ports
- Put all services on one bridge network.
- Stable external ports:
  - MySQL: `3306`
  - Redis: `6379`
  - Milvus: `19530`
  - Java service: `8080`
  - Python service: `8001`

## 3. Healthchecks
- MySQL: `mysqladmin ping`
- Redis: `redis-cli ping`
- Java service: Spring Boot health endpoint if available
- Python service: lightweight `/health` endpoint
- Milvus: use the official image's supported health mechanism instead of assuming container-start means ready

Prefer `depends_on` with health conditions for application services.

## 4. Volumes
- Persist MySQL data.
- Persist MinIO and Milvus data.
- Consider mounting Python BM25 index storage if local rebuild cost matters.

## 5. Environment Variables
Keep secrets and connection settings out of committed literals:
- `OPENAI_API_KEY`
- `DASHSCOPE_API_KEY`
- database credentials
- Redis password if enabled
- Milvus connection settings

## 6. Common Pitfalls
- Starting Java or Python before Milvus is actually ready.
- Baking secrets directly into `docker-compose.yml`.
- Forgetting to persist Milvus-related storage.
- Using localhost inside containers instead of service names.
