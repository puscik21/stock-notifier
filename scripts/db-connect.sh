#!/usr/bin/env bash

# Connect to PostgreSQL inside the docker image
docker compose exec db psql -U puscik -d stock_notifier_db
