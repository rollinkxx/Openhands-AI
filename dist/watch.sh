#!/usr/bin/env bash
# Jaga dua port tetap hidup. Dijalankan dengan setsid supaya tidak ikut mati saat sesi terminal
# berakhir; container/sandbox yang restart tetap mematikan ini — jalankan ulang setelah restart.
cd "$(dirname "$0")" || exit 1
while true; do
  ./serve.sh 12000 >/dev/null 2>&1
  ./serve.sh 12001 >/dev/null 2>&1
  sleep 10
done
