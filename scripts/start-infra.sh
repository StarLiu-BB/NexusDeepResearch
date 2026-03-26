#!/usr/bin/env bash
set -euo pipefail

docker compose up -d mysql redis etcd minio milvus
docker compose ps
