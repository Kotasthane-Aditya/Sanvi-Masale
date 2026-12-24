SHELL := /bin/bash
.ONESHELL:

.PHONY: demo help install build typecheck test dev-backend dev-customer dev-admin dev-warehouse dev-all docker-config docker-up docker-down clean

help:
	@echo "Available targets:"
	@echo "  make demo           Run the client demo (sample data, all portals)"
	@echo "  make install        Install backend and frontend dependencies"
	@echo "  make build          Build backend and all frontends"
	@echo "  make typecheck      Run TypeScript checks for all portals"
	@echo "  make test           Run backend tests"
	@echo "  make dev-backend    Run the API on port 8080"
	@echo "  make dev-customer   Run the customer portal on port 3000"
	@echo "  make dev-admin      Run the admin portal on port 3001"
	@echo "  make dev-warehouse  Run the warehouse portal on port 3002"
	@echo "  make dev-all        Show how to run the four processes"
	@echo "  make docker-config  Validate docker-compose.yml (no daemon required)"
	@echo "  make docker-up      Start the full stack with Docker Compose"
	@echo "  make docker-down    Stop the Docker Compose stack"
	@echo "  make clean          Remove build outputs"

demo:
	./scripts/demo.sh

install:
	npm --prefix apps/customer-portal ci
	npm --prefix apps/admin-portal ci
	npm --prefix apps/warehouse-portal ci
	cd backend && ./mvnw -B dependency:go-offline

build:
	npm --prefix apps/customer-portal run build
	npm --prefix apps/admin-portal run build
	npm --prefix apps/warehouse-portal run build
	set -a; [ -f .env ] && . ./.env || true; set +a; cd backend && ./mvnw -B clean package

typecheck:
	npm --prefix apps/customer-portal run typecheck
	npm --prefix apps/admin-portal run typecheck
	npm --prefix apps/warehouse-portal run typecheck

test:
	set -a; [ -f .env ] && . ./.env || true; set +a; cd backend && ./mvnw -B test

dev-backend:
	set -a; [ -f .env ] && . ./.env || true; set +a; cd backend && ./mvnw -B spring-boot:run

dev-customer:
	set -a; [ -f .env ] && . ./.env || true; set +a; npm --prefix apps/customer-portal run dev

dev-admin:
	set -a; [ -f .env ] && . ./.env || true; set +a; npm --prefix apps/admin-portal run dev

dev-warehouse:
	set -a; [ -f .env ] && . ./.env || true; set +a; npm --prefix apps/warehouse-portal run dev

dev-all:
	@echo "Run each portal in a separate terminal: make dev-customer, dev-admin, dev-warehouse, dev-backend"

docker-config:
	docker-compose config

docker-up:
	docker-compose up --build

docker-down:
	docker-compose down

clean:
	rm -rf apps/customer-portal/.next apps/admin-portal/.next apps/warehouse-portal/.next backend/target
