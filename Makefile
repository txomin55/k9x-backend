.DEFAULT_GOAL := help
.PHONY: help verify run

help:
	@echo "make verify   # build and every unit test: the check any change must pass"
	@echo "make run      # start the API locally (needs Postgres and .env.local, see README)"

verify:
	./gradlew check

run:
	./gradlew :k9x-backend-loader:bootRun
