---
name: docker-compose-stack
description: "Use when creating or reviewing Docker Compose files for Nexus DeepResearch local development, especially MySQL, Redis, Milvus, service healthchecks, startup ordering, volumes, and environment variable injection."
---

# Docker Compose Stack

## Overview
Use this skill for local infrastructure and multi-service development setup. It keeps Docker Compose aligned with the project's MySQL, Redis, Milvus, Java service, and Python service boundaries.

## Use This Skill When
- Creating or editing `docker-compose.yml`.
- Adding healthchecks, named volumes, or startup ordering.
- Wiring Java and Python services to MySQL, Redis, or Milvus.
- Reviewing local-development environment variable usage.

## Core Workflow
1. Put all local services on one predictable bridge network.
2. Use healthchecks and `depends_on` conditions so application services do not start blind.
3. Keep secrets in environment variables or `.env`, not inline in committed compose files.
4. Persist stateful services with named volumes.
5. Keep application ports and internal hostnames stable across local environments.

## Guardrails
- MySQL, Redis, and Milvus must be available for realistic local integration work.
- Milvus local stacks often require supporting services such as etcd and MinIO; model the full dependency chain rather than treating Milvus as a magic single container.
- Expose Java on `8080` and Python on `8001` unless there is a documented reason to change them.
- Pair this skill with `$milvus-vector-db` when compose changes affect Milvus persistence or index behavior.

## References
- Read `references/compose-layout.md` for service layout, healthchecks, and environment-variable guidance.
