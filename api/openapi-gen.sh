#!/bin/bash
set -e

rm -rf ./src/main/resources/openapi.yaml

rm -rf ./src/main/kotlin/org/ctc/api/models/

find ./src/main/kotlin/org/ctc/api/apis/ ! -name '*DelegateImpl.kt' -type f -exec rm -f {} +

docker run --rm \
    -v "$(pwd)/../openapi.yaml:/openapi.yaml" \
    -v "$(pwd):/api" \
    --user $(id -u):$(id -g) \
    openapitools/openapi-generator-cli:v7.12.0 generate \
    -i /openapi.yaml \
    -g kotlin-spring \
    -c /api/openapi_server_conf.yaml \
    -o /api/ \
    --enable-post-process-file
