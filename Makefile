.DEFAULT_GOAL := help
.PHONY: help verify run

help:
	@echo "make verify   # build and every unit test: the check any change must pass"
	@echo "              # LOCAL_STUBS=1 builds against the stubs of a contract not published yet"
	@echo "              # DOCS_REVIEWED=1 when the code of an endpoint changed but its guide is still true"
	@echo "make run      # start the API locally (needs Postgres and .env.local, see README)"

verify:
	@DOCS_REVIEWED=$(DOCS_REVIEWED) python3 scripts/check_endpoint_docs.py
	./gradlew check $(if $(LOCAL_STUBS),-PlocalStubs)

run:
	./gradlew :k9x-backend-loader:bootRun
