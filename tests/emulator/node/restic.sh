#!/bin/bash
# The podman of the trial's backup server (net.sh, keeps_files): no container in the container, restic itself runs where its image would.
# What kiwi-server's backup-open.sh asks of podman is run, stop, rm and image inspect.
case $1 in
  run) shift; name=x; run=restic
    while [[ $1 == -* ]]; do case $1 in
      --entrypoint) run=$2; shift 2;; --name) name=$2; shift 2;;
      --mount) [[ $2 != *destination=/repo,* ]] || { at=${2#*source=}; ln -sfn "${at%%,*}" /repo; }; shift 2;;
      --network|--log-driver|--security-opt|--memory) shift 2;; *) shift;; esac; done
    shift; setsid "$run" "$@" <&0 & echo $! > "/run/$name.pid"; wait $!;;
  stop) p=$(cat "/run/${*: -1}.pid" 2>/dev/null) && kill -TERM -- "-$p" 2>/dev/null; for _ in 1 2 3 4 5 6 7 8 9 10; do kill -0 "$p" 2>/dev/null || break; sleep 1; done; exit 0;;
esac
