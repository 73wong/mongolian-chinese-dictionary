#!/bin/zsh
cd -- "${0:A:h}"
python3 tools/optional_n_review.py --open || read "?启动失败，按回车退出…"
