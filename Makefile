SHELL := /bin/bash

COMPOSE ?= docker compose
PROJECT_NAME ?= quickbite
FRONTEND_DIR := frontend
BACKEND_DIR := backend
MODE ?= release
COMPONENT ?= all
DOCKER ?= 1

ifeq ($(filter $(MODE),debug release),)
$(error MODE must be debug or release)
endif

ifeq ($(filter $(COMPONENT),frontend backend all),)
$(error COMPONENT must be frontend, backend, or all)
endif

ifeq ($(filter $(DOCKER),0 1),)
$(error DOCKER must be 0 or 1)
endif

ifeq ($(MODE),debug)
FRONTEND_BUILD_FLAGS := --mode development --minify false --sourcemap
BACKEND_BUILD_FLAGS := -DskipTests
else
FRONTEND_BUILD_FLAGS := --mode production
BACKEND_BUILD_FLAGS :=
endif

.DEFAULT_GOAL := help
.PHONY: help build build-frontend build-backend build-all docker-build up down stop

help:
	@printf '%s\n' \
		'Usage:' \
		'  make build                               Build all local artifacts and Docker images' \
		'  make build MODE=debug COMPONENT=backend  Build backend only' \
		'  make build MODE=release COMPONENT=frontend DOCKER=0  Skip Docker images' \
		'  make docker-build MODE=debug             Build Docker images only' \
		'  make up MODE=release                     Clean unfinished stack, then start services' \
		'  make down                                Stop services and delete Compose volumes' \
		'  make stop                                Alias for down'

build: build-$(COMPONENT)

build-frontend:
	@if [ ! -d "$(FRONTEND_DIR)/node_modules" ]; then \
		npm --prefix "$(FRONTEND_DIR)" ci; \
	fi
	npm --prefix "$(FRONTEND_DIR)" run build -- $(FRONTEND_BUILD_FLAGS)
ifeq ($(DOCKER),1)
	BUILD_MODE=$(MODE) $(COMPOSE) build frontend
endif

build-backend:
	mvn -f "$(BACKEND_DIR)/pom.xml" -B $(BACKEND_BUILD_FLAGS) package
ifeq ($(DOCKER),1)
	BUILD_MODE=$(MODE) $(COMPOSE) build backend
endif

build-all: build-frontend build-backend

docker-build:
	BUILD_MODE=$(MODE) $(COMPOSE) build

up:
	@if [ -n "$$($(COMPOSE) ps -aq)" ] || \
		[ -n "$$(docker volume ls -q \
			--filter label=com.docker.compose.project=$(PROJECT_NAME) \
			--filter label=com.docker.compose.volume=mysql-data)" ]; then \
		echo "Previous Compose state detected; running down first."; \
		$(MAKE) down; \
	else \
		echo "Previous stack is already down."; \
	fi
	BUILD_MODE=$(MODE) $(COMPOSE) up -d

down:
	$(COMPOSE) down --volumes

stop: down
