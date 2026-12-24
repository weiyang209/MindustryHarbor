FROM eclipse-temurin:21-jre-jammy@sha256:48841ca9a17ccf207f8dcdb68fb35032e1994620c3a2458868ffbcd5afe9c3ba
COPY client/ /opt/player/
COPY game /usr/local/bin/game
RUN useradd -m -u 15001 player && chmod 755 /usr/local/bin/game && install -d -o player -g player /app
WORKDIR /app
CMD ["sleep","infinity"]
