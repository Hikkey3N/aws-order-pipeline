.PHONY: build test package sam-build deploy-dev deploy-prod clean

build:
	mvn compile -q

test:
	mvn test

package:
	mvn clean package -q

sam-build:
	mvn clean package -q
	sam build

deploy-dev:
	mvn clean package -q
	sam build
	sam deploy \
		--parameter-overrides Stage=dev \
		--stack-name order-pipeline-dev \
		--resolve-s3 \
		--capabilities CAPABILITY_IAM \
		--no-confirm-changeset \
		--no-fail-on-empty-changeset

deploy-prod:
	mvn clean package -q
	sam build
	sam deploy \
		--parameter-overrides Stage=prod \
		--stack-name order-pipeline-prod \
		--resolve-s3 \
		--capabilities CAPABILITY_IAM

local:
	sam local start-api

clean:
	mvn clean
	rm -rf .aws-sam/
