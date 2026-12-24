ARG PLAYER=local-player:unconfigured
FROM ${PLAYER}
ADD python.tgz /opt/
COPY clients/ /opt/clients/
COPY bridge.py /opt/bridge.py
ENV PATH="/opt/clients:/opt/python/bin:$PATH" \
    DISABLE_AUTOUPDATER=1 CLAUDE_CODE_DISABLE_NONESSENTIAL_TRAFFIC=1 \
    CLAUDE_CODE_DISABLE_BACKGROUND_TASKS=1 CLAUDE_CODE_DISABLE_AUTO_MEMORY=1 \
    CLAUDE_CODE_NO_FLICKER=1 CLAUDE_CODE_DISABLE_FEEDBACK_SURVEY=1 \
    ANTHROPIC_MAX_RETRIES=0 API_MAX_RETRIES=0
ARG CLIENT
RUN chmod 644 /opt/bridge.py && chmod -R a+rX /opt/clients && chmod 755 /opt/clients/* \
 && ln -s /opt/python/bin/python3 /usr/local/bin/python3 \
 && ln -s /opt/python/bin/python3 /usr/local/bin/python \
 && ln -s "/opt/clients/$CLIENT" "/usr/local/bin/$CLIENT" \
 && if test -x /opt/clients/rg; then ln -s /opt/clients/rg /usr/local/bin/rg; fi \
 && python3 -IB -c "import ctypes, json, http.server, ssl, sqlite3; ctypes.CDLL('libzstd.so.1')"
