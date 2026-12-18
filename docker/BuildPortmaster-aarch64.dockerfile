FROM ghcr.io/monkeyx-net/portmaster-build-templates/portmaster-builder:aarch64-latest

ENV DEBIAN_FRONTEND=noninteractive

RUN apt-get update && apt-get install -y --no-install-recommends \
        build-essential ca-certificates gcc-10 g++-10 git innoextract unshield wget \
        libavcodec-dev libavformat-dev libavutil-dev libswresample-dev libswscale-dev \
        libbz2-dev libicu-dev libluajit-5.1-dev liblzma-dev libminizip-dev \
        libsdl2-dev libsdl2-image-dev libsdl2-mixer-dev libsdl2-ttf-dev \
        libsquish-dev libsqlite3-dev ninja-build zlib1g-dev \
    && rm -rf /var/lib/apt/lists/*

ENV CC=gcc-10
ENV CXX=g++-10

ARG BOOST_VERSION=1.88.0
ARG BOOST_DIR=boost_1_88_0
RUN wget -q "https://archives.boost.io/release/${BOOST_VERSION}/source/${BOOST_DIR}.tar.gz" -O /tmp/boost.tar.gz \
    && tar -xzf /tmp/boost.tar.gz -C /tmp \
    && cd "/tmp/${BOOST_DIR}" \
    && ./bootstrap.sh --prefix=/usr/local \
    && ./b2 -j"$(nproc)" toolset=gcc-10 cxxstd=20 link=shared runtime-link=shared threading=multi \
        --with-filesystem --with-iostreams --with-program_options install \
    && rm -rf /tmp/boost.tar.gz "/tmp/${BOOST_DIR}"

ARG TBB_VERSION=2021.12.0
RUN wget -q "https://github.com/oneapi-src/oneTBB/archive/refs/tags/v${TBB_VERSION}.tar.gz" -O /tmp/tbb.tar.gz \
    && mkdir /tmp/tbb \
    && tar -xzf /tmp/tbb.tar.gz -C /tmp/tbb --strip-components=1 \
    && cmake -S /tmp/tbb -B /tmp/tbb/build -G Ninja \
        -DCMAKE_BUILD_TYPE=Release -DTBB_TEST=OFF -DCMAKE_INSTALL_PREFIX=/usr/local \
    && cmake --build /tmp/tbb/build --target install --parallel "$(nproc)" \
    && rm -rf /tmp/tbb /tmp/tbb.tar.gz \
    && ldconfig

WORKDIR /vcmi
CMD ["bash", "CI/build_portmaster.sh"]
