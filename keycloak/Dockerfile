FROM keycloak/keycloak:26.8

ENV KC_DB=mysql \
    KC_CACHE=local \
    KC_HEALTH_ENABLED=true \
    KC_HTTP_RELATIVE_PATH=/auth

RUN /opt/keycloak/bin/kc.sh build
