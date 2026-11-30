# qKnow 统一命令入口（构建/测试/运行/前端的唯一真相源）
# 用法：make <目标>，直接运行 make 查看帮助
# 说明：AI 助手与人类贡献者一律通过本文件操作，避免散落长命令

SHELL := /bin/sh

MVN            := mvn
UI_DIR         := qknow-ui
NPM_REGISTRY   := https://registry.npmmirror.com
ASPOSE_REPO    := $(HOME)/.m2/repository/com
SPRING_PROFILE := dev

.PHONY: help env-check build compile test test-module dev pkg \
        ui-install ui-dev ui-build ui-lint ui-lint-fix

help: ## 显示所有可用目标
	@grep -E '^[a-zA-Z_-]+:.*?## ' $(MAKEFILE_LIST) | \
		awk 'BEGIN {FS = ":.*?## "}; {printf "  \033[36m%-14s\033[0m %s\n", $$1, $$2}'
	@echo ''
	@echo '  test-module 用法: make test-module M=qknow-module-kg/qknow-module-kg-biz'

env-check: ## 校验 JDK/Maven 版本，并确认 aspose 本地依赖已装入仓库（缺失则自动安装）
	@java -version 2>&1 | head -1
	@mvn -v | head -1
	@if [ ! -f $(ASPOSE_REPO)/aspose-cells-java/aspose-cells-java/21.8/aspose-cells-java-21.8.jar ]; then \
		echo "[env-check] 安装 aspose-cells 到本地 Maven 仓库..."; \
		$(MVN) -q install:install-file -Dfile=lib/aspose-cells-21.8.cracked.jar \
			-DgroupId=com.aspose-cells -DartifactId=aspose-cells-java -Dversion=21.8 -Dpackaging=jar; \
	fi
	@if [ ! -f $(ASPOSE_REPO)/aspose-words-java/aspose-words-java/15.8.0/aspose-words-java-15.8.0.jar ]; then \
		echo "[env-check] 安装 aspose-words 到本地 Maven 仓库..."; \
		$(MVN) -q install:install-file -Dfile=lib/aspose-words-15.8.0-jdk16.jar \
			-DgroupId=com.aspose-words -DartifactId=aspose-words-java -Dversion=15.8.0 -Dpackaging=jar; \
	fi
	@echo "[env-check] 环境就绪"

build: ## 全量构建所有模块（跳过测试）
	$(MVN) clean install -DskipTests

compile: ## 快速编译检查（并行，不打包）
	$(MVN) -q -T 1C compile -DskipTests

test: ## 运行全部后端测试
	$(MVN) test

test-module: ## 按模块运行测试：make test-module M=qknow-module-kg/qknow-module-kg-biz
	@test -n "$(M)" || { echo "用法: make test-module M=<模块路径>"; exit 1; }
	$(MVN) test -pl $(M) -am

dev: ## 本地启动后端服务（qknow-server，端口 8090，profile=dev，可 SPRING_PROFILE=xxx 覆盖）
	$(MVN) install -pl qknow-server -am -DskipTests
	$(MVN) -pl qknow-server spring-boot:run -Dspring-boot.run.profiles=$(SPRING_PROFILE)

pkg: ## 打包（等价于 package.sh，跳过测试）
	$(MVN) -Dmaven.test.skip=true clean package

ui-install: ## 前端安装依赖
	cd $(UI_DIR) && npm install --registry=$(NPM_REGISTRY)

ui-dev: ## 前端本地开发（http://localhost）
	cd $(UI_DIR) && npm run dev

ui-build: ## 前端生产构建
	cd $(UI_DIR) && npm run build:prod

ui-lint: ## 前端代码检查
	cd $(UI_DIR) && npm run eslint:lint

ui-lint-fix: ## 前端自动修复
	cd $(UI_DIR) && npm run eslint:fix
