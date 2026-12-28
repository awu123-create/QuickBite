ifeq ($(OS),Windows_NT)
	ifeq ($(findstring sh,$(notdir $(SHELL))),sh)
		MVNW := ./mvnw.cmd
	else
		MVNW := .\mvnw.cmd
	endif
else
	MVNW := ./mvnw
endif

COMPOSE ?= docker compose
IT_PROJECT ?= quickbite-it
IT_MYSQL_PORT ?= 13306
IT_MYSQL_CONTAINER ?= $(IT_PROJECT)-mysql
IT_DB_URL := jdbc:mysql://localhost:$(IT_MYSQL_PORT)/quickbite?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false
FRONTEND_DEPS_STAMP := frontend/node_modules/.package-lock.json
ANDROID_HOME ?= $(HOME)/Android/Sdk
CAPACITOR_SERVER_URL ?=

.PHONY: help setup-hooks format openapi-check backend-verify backend-it frontend-verify check android-sync android-debug

help:
	@echo "QuickBite commands:"
	@echo "  make setup-hooks      Install local pre-commit and commit-msg hooks"
	@echo "  make format           Bundle OpenAPI, regenerate Orval client, and format backend & frontend"
	@echo "  make openapi-check    Verify OpenAPI bundle, Redocly lint, and Orval generated client drift"
	@echo "  make backend-verify   Run backend Error Prone, unit/ArchUnit tests, Spotless & Checkstyle"
	@echo "  make frontend-verify  Run frontend oxfmt, oxlint boundaries, vue-tsc & vite build"
	@echo "  make check            Run all container-free checks (openapi + backend + frontend)"
	@echo "  make backend-it       Run integration tests against an isolated MySQL 8.4 container"
	@echo "  make android-sync     Sync frontend assets and server URL into Capacitor Android"
	@echo "  make android-debug    Build customer, courier and merchant debug APKs"

setup-hooks:
	pre-commit install --install-hooks --hook-type pre-commit --hook-type commit-msg

$(FRONTEND_DEPS_STAMP): frontend/package.json frontend/package-lock.json
	npm --prefix frontend ci

format: $(FRONTEND_DEPS_STAMP)
	cd backend && $(MVNW) -B spotless:apply
	./scripts/bundle-openapi.sh
	npm --prefix frontend run api:generate
	npm --prefix frontend run format

openapi-check: $(FRONTEND_DEPS_STAMP)
	./scripts/bundle-openapi.sh --check
	npm --prefix frontend run openapi:lint
	@set -e; \
	tmpdir="$$(mktemp -d)"; \
	trap 'rm -rf "$$tmpdir"' EXIT; \
	if [ -d frontend/src/shared/api/generated ]; then \
		cp -R frontend/src/shared/api/generated "$$tmpdir/before"; \
	else \
		mkdir -p "$$tmpdir/before"; \
	fi; \
	restore() { \
		rm -rf frontend/src/shared/api/generated; \
		if [ -n "$$(ls -A "$$tmpdir/before" 2>/dev/null)" ]; then \
			cp -R "$$tmpdir/before" frontend/src/shared/api/generated; \
		fi; \
	}; \
	if ! npm --prefix frontend run --silent api:generate >/dev/null; then \
		restore; \
		echo "Orval client generation failed." >&2; \
		exit 1; \
	fi; \
	if ! diff -ru "$$tmpdir/before" frontend/src/shared/api/generated; then \
		restore; \
		echo "Generated frontend OpenAPI client is stale; run 'make format' or 'npm --prefix frontend run api:generate'." >&2; \
		exit 1; \
	fi

backend-verify:
	cd backend && $(MVNW) -B verify

frontend-verify: $(FRONTEND_DEPS_STAMP)
	npm --prefix frontend run verify

check:
	$(MAKE) openapi-check
	$(MAKE) backend-verify
	$(MAKE) frontend-verify

backend-it:
	@set -e; \
	cleanup() { \
		MYSQL_CONTAINER_NAME=$(IT_MYSQL_CONTAINER) \
		MYSQL_PORT=$(IT_MYSQL_PORT) \
		$(COMPOSE) -p $(IT_PROJECT) down --volumes >/dev/null; \
	}; \
	trap cleanup EXIT; \
	MYSQL_CONTAINER_NAME=$(IT_MYSQL_CONTAINER) \
	MYSQL_PORT=$(IT_MYSQL_PORT) \
	MYSQL_DATABASE=quickbite \
	MYSQL_USER=quickbite \
	MYSQL_PASSWORD=quickbite \
	MYSQL_ROOT_PASSWORD=quickbite-root \
	$(COMPOSE) -p $(IT_PROJECT) up -d --wait mysql; \
	status=0; \
	( cd backend && \
		QUICKBITE_IT=true \
		DB_URL='$(IT_DB_URL)' \
		DB_USERNAME=quickbite \
		DB_PASSWORD=quickbite \
		$(MVNW) -B test -Dtest='*IntegrationTest,*IT' ) || status=$$?; \
	if [ $$status -ne 0 ]; then \
		MYSQL_CONTAINER_NAME=$(IT_MYSQL_CONTAINER) \
		MYSQL_PORT=$(IT_MYSQL_PORT) \
		$(COMPOSE) -p $(IT_PROJECT) logs --no-color --tail=200 >&2; \
	fi; \
	exit $$status

android-sync: $(FRONTEND_DEPS_STAMP)
	@test -n "$(CAPACITOR_SERVER_URL)" || (echo "CAPACITOR_SERVER_URL is required, for example http://192.168.1.10:5173" >&2; exit 2)
	cd frontend && CAPACITOR_SERVER_URL="$(CAPACITOR_SERVER_URL)" npm run android:sync

android-debug: $(FRONTEND_DEPS_STAMP)
	@test -n "$(CAPACITOR_SERVER_URL)" || (echo "CAPACITOR_SERVER_URL is required, for example http://192.168.1.10:5173" >&2; exit 2)
	cd frontend && CAPACITOR_SERVER_URL="$(CAPACITOR_SERVER_URL)" ANDROID_HOME="$(ANDROID_HOME)" npm run android:debug-apks
