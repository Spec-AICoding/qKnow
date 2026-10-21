FROM mcr.microsoft.com/devcontainers/base:ubuntu-22.04

# JDK 17
RUN apt-get update && apt-get install -y openjdk-17-jdk git curl unzip wget

# Maven 3.9
ARG MAVEN_VERSION=3.9.6
RUN wget -qO /tmp/maven.tar.gz \
    https://dlcdn.apache.org/maven/maven-3/${MAVEN_VERSION}/binaries/apache-maven-${MAVEN_VERSION}-bin.tar.gz \
    && tar -xzf /tmp/maven.tar.gz -C /opt \
    && ln -s /opt/apache-maven-${MAVEN_VERSION} /opt/maven \
    && rm /tmp/maven.tar.gz
ENV PATH="/opt/maven/bin:$PATH"
ENV JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64

# Node 18
RUN curl -fsSL https://deb.nodesource.com/setup_18.x | bash - \
    && apt-get install -y nodejs
