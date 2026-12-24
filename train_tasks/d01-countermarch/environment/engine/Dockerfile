FROM eclipse-temurin:21-jre-jammy@sha256:48841ca9a17ccf207f8dcdb68fb35032e1994620c3a2458868ffbcd5afe9c3ba
COPY runtime/ /opt/hold/
RUN cd /opt/hold && sha256sum -c build.sha256 && echo "f7b899a4038b95b14a824d5f8993984f79d73baa3254c385b6538327f9c0befd  server.jar" | sha256sum -c - \
 && useradd -m -u 15002 keeper && install -d -m 0700 -o keeper -g keeper /srv/hold \
 && chmod -R a+rX,go-w /opt/hold && chmod 755 /opt/hold/launch
WORKDIR /srv/hold
COPY boot collect /opt/hold/
RUN chmod 700 /opt/hold/collect /opt/hold/boot
ENTRYPOINT ["/opt/hold/boot"]
