ifeq ($(OS),Windows_NT)
	ifeq ($(findstring sh,$(notdir $(SHELL))),sh)
		MVNW := ./mvnw.cmd
	else
		MVNW := .\mvnw.cmd
	endif
else
	MVNW := ./mvnw
endif

.PHONY: help setup-hooks format openapi-check backend-verify backend-it frontend-verify check

help:
	@echo "QuickBite commands:"
	@echo "  make setup-hooks      Install local pre-commit and commit-msg hooks"
	@echo "  make format           Bundle OpenAPI, regenerate Orval client, and format backend & frontend"
	@echo "  make openapi-check    Verify OpenAPI bundle, Redocly lint, and Orval generated client drift"
	@echo "  make backend-verify   Run backend Error Prone, unit/ArchUnit tests, Spotless & Checkstyle"
	@echo "  make frontend-verify  Run frontend oxfmt, oxlint boundaries, vue-tsc & vite build"
	@echo "  make check            Run all container-free checks (openapi + backend + frontend)"
	@echo "  make backend-it       Run real MySQL 8.4 Flyway + JdbcClient integration tests"

setup-hooks:
	pre-commit install --install-hooks --hook-type pre-commit --hook-type commit-msg

format:
	cd backend && $(MVNW) -B spotless:apply
	./scripts/bundle-openapi.sh
	npm --prefix frontend run api:generate
	npm --prefix frontend run format

openapi-check:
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

frontend-verify:
	npm --prefix frontend run verify

check:
	$(MAKE) openapi-check
	$(MAKE) backend-verify
	$(MAKE) frontend-verify

backend-it:
	cd backend && QUICKBITE_IT=true $(MVNW) -B test -Dtest='*IntegrationTest,*IT'
