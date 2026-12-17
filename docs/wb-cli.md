# wb コマンド仕様

このファイルは `wb agents sync` が生成します（手で編集しない）。機械向けは `wb help --json`。

## 共通

- `--json`: 機械向けの JSON で出力する（{"ok":true,"data":…} / {"ok":false,"error":…}）
- `--dry-run`: 実行せず、何をするかだけ表示する
- `--project`: 対象の製品（省略時は今いるフォルダから探す）
- 出力: {"ok": true, "data": {...}} または {"ok": false, "error": {"code": "...", "message": "..."}}（失敗でも結果がある場合は data も付く）
- 終了コード: 0 成功 / 1 失敗 / 2 引数誤り / 3 製品が見つからない

## コマンド

### wb new product

製品リポジトリをテンプレートから作り、git init する

`wb new product [OPTIONS] <NAME>`

- `<name>`（必須）: 
- `--title`: 表示名（省略時は name）
- `--no-git`: git init しない
- data: `{kind, name, path, dry_run, actions:[{kind,target}]}`

### wb new research

research/ に調査メモを作る

`wb new research [OPTIONS] <NAME>`

- `<name>`（必須）: 
- `--title`: 
- data: `{kind, name, path, dry_run, actions:[{kind,target}]}`

### wb new pcb

基板を追加（hw/pcb/<name>/、library/kicad-template があればコピー）

`wb new pcb [OPTIONS] <NAME>`

- `<name>`（必須）: 
- data: `{kind, name, path, dry_run, actions:[{kind,target}]}`

### wb new part

機構部品を追加（hw/mech/<name>/）

`wb new part [OPTIONS] <NAME>`

- `<name>`（必須）: 
- data: `{kind, name, path, dry_run, actions:[{kind,target}]}`

### wb new fw

FW ターゲットを追加（fw/<target>/、esp* なら build/flash/monitor タスクも）

`wb new fw [OPTIONS] <TARGET>`

- `<target>`（必須）: 
- data: `{kind, name, path, dry_run, actions:[{kind,target}]}`

### wb new sw

アプリを追加（sw/<kind>/、kind は android / ios / web / desktop）

`wb new sw [OPTIONS] <KIND>`

- `<kind>`（必須）: 
- data: `{kind, name, path, dry_run, actions:[{kind,target}]}`

### wb new file

空のファイルを作る（今いるフォルダから）

`wb new file [OPTIONS] <PATH>`

- `<path>`（必須）: 
- data: `{kind, name, path, dry_run, actions:[{kind,target}]}`

### wb new folder

空のフォルダを作る（今いるフォルダから）

`wb new folder [OPTIONS] <PATH>`

- `<path>`（必須）: 
- data: `{kind, name, path, dry_run, actions:[{kind,target}]}`

### wb promote

調査メモ（research/）を製品に昇格する

`wb promote [OPTIONS] <NAME>`

- `<name>`（必須）: 
- data: `{kind, name, path, dry_run, actions:[{kind,target}]}`

### wb list

製品・調査の一覧（status 付き）

`wb list [OPTIONS]`

- data: `{root, products:[{name,kind,title,status,path,error?}], research:[…]}`

### wb status

製品の要約：status.md、未コミット、最新の決定

`wb status [OPTIONS]`

- `--all`: 全製品の git の安全度（未コミット・未 push・remote なし）を一覧にする
- data: `{name,title,status,path,branch,uncommitted,changes:[{code,path}],current:[],next:[],last_decision,inbox}`

### wb path

main・case-top などの場所を表示する（名前なしで一覧）

`wb path [OPTIONS] [TARGET]`

- `<target>`: 要素名（main / pcb:main）、場所（root / docs / inbox / status …）、または相対パス
- `--copy`: クリップボードにコピーする
- data: `{target:{name,kind,label,rel,path,exists,files}, copied} / 名前なし: {project, targets:[…]}`

### wb find

全製品を横断してファイル名（あいまい）と本文を検索する

`wb find [OPTIONS] <QUERY>...`

- `<query>`（必須）: 
- `--names`: ファイル名だけ検索する
- `--limit`: 最大件数
- data: `{query, hits:[{project,rel,path,by:name|content,score,line?,text?}]}`

### wb open

拡張子に応じたアプリで開く（.kicad_pro → KiCad など）。github で GitHub を開く

`wb open [OPTIONS] <TARGET>`

- `<target>`（必須）: 
- `--with`: アプリ名を指定（vscode / kicad / cad / jwcad / android-studio / folder など）
- data: `{path, app, command:[], dry_run}`

### wb ai

製品フォルダで AI CLI を起動する（前回の続きから。claude なら claude --continue）

`wb ai [OPTIONS] <NAME>`

- `<name>`（必須）: claude / codex / gemini / local（config.toml の [ai] で追加・変更）
- data: `{ai, cwd, command, dry_run, exit_code}`

### wb prompt add

依頼を履歴に追記する

`wb prompt add [OPTIONS] <TEXT>...`

- `<text>`（必須）: 
- `--to`: 送り先（claude など）
- data: `{file, entry:{time,to,text}, actions}`

### wb prompt list

新しい順に一覧

`wb prompt list [OPTIONS]`

- `--limit`: 
- data: `{file, prompts:[{time,to,text}]}`

### wb run

hub.toml の tasks を実行する（タスク名なしで一覧）

`wb run [OPTIONS] [TASK]`

- `<task>`: 
- `--arg`: 実行時に聞く値（例: --arg port=COM3）
- data: `{task,cwd,command,dry_run,success,exit_code,summary:[],tail:[]} / タスク名なし: {project, tasks:[{name,cwd,run,ask,note}]}`

### wb note

inbox/notes.md に日時付きでメモを追記する

`wb note [OPTIONS] <TEXT>...`

- `<text>`（必須）: 
- data: `{file, line, dry_run, actions}`

### wb decide

docs/decisions.md に「日付 / 決定 / 理由」を追記する

`wb decide [OPTIONS] <TEXT>...`

- `<text>`（必須）: 
- `--why`: 理由
- data: `{file, line, dry_run, actions}`

### wb bench new

docs/bench/YYYY-MM-DD-<題名>.md を作る

`wb bench new [OPTIONS] <TITLE>...`

- `<title>`（必須）: 
- data: `{file, line, dry_run, actions}`

### wb agents sync

AGENTS.md の「構成」「wb コマンド」節、CLAUDE.md、docs/wb-cli.md を更新する

`wb agents sync [OPTIONS]`

- data: `{project, changed:[], actions}`

### wb capture

画面全体をキャプチャして inbox に保存（範囲選択と注釈はアプリの Ctrl+Alt+S）

`wb capture [OPTIONS]`

- data: `{path, at:"@inbox/…", actions}`

### wb bom md

bom.csv から Markdown の表を作る

`wb bom md [OPTIONS]`

- `--write`: hw/bom.md に書く
- data: `{source, markdown, written, actions}`

### wb bom check

library/inventory.csv と照合し、ある / ない / 足りない数を出す

`wb bom check [OPTIONS]`

- data: `{bom, inventory, lines:[{refs,name,value,lcsc,need,have,state:ok|short|none}], ok, short, missing}`

### wb lib add

library/models の STEP 等を製品の hw/models にコピーする

`wb lib add [OPTIONS] <MODEL>`

- `<model>`（必須）: 
- data: `{from, to, actions}`

### wb inbox list

一覧（新しい順）

`wb inbox list [OPTIONS]`

- data: `{dir, project, items:[{name,path,size,modified,is_image,annotated}]}`

### wb inbox add

ファイルを inbox にコピーする（名前は YYYY-MM-DD_HHMMSS）

`wb inbox add [OPTIONS] <FILE>`

- `<file>`（必須）: 
- data: `{path, at:"@inbox/…", actions}`

### wb inbox move

整理: img（docs/img）/ bench（docs/bench）/ archive（_archive/inbox）/ product:<名前>

`wb inbox move [OPTIONS] <FILE> <DEST>`

- `<file>`（必須）: 
- `<dest>`（必須）: 
- `--name`: 新しい名前（拡張子なし）
- data: `{from, to, actions}`

### wb git status

変更一覧・ブランチ・リモート・追加ボタン・タグ候補

`wb git status [OPTIONS]`

- data: `{project,is_repo,branch,remote,changes:[{code,path,size,large}],buttons:[{label,run,confirm,source,needs_confirm}],tag_suggestions:[]}`

### wb git commit

指定ファイル（省略時は全部）を add して commit

`wb git commit [OPTIONS] --message <MESSAGE> [PATHS]...`

- `--message`（必須）: コミットメッセージ
- `<paths>`: 対象のファイル（製品フォルダからの相対）
- `--allow-large`: 100MB を超えるファイルがあっても commit する
- data: `{command, output, dry_run} / git tag 名前なし: {suggestions:[]}`

### wb git push

git push（上流が無ければ origin に設定）

`wb git push [OPTIONS]`

- data: `{command, output, dry_run} / git tag 名前なし: {suggestions:[]}`

### wb git pull

git pull --rebase

`wb git pull [OPTIONS]`

- data: `{command, output, dry_run} / git tag 名前なし: {suggestions:[]}`

### wb git sync

pull --rebase してから push

`wb git sync [OPTIONS]`

- data: `{command, output, dry_run} / git tag 名前なし: {suggestions:[]}`

### wb git tag

版を打つ（git tag）。名前なしで hub.toml から候補を出す

`wb git tag [OPTIONS] [NAME]`

- `<name>`: 
- data: `{command, output, dry_run} / git tag 名前なし: {suggestions:[]}`

### wb git log

履歴（タグ付き）

`wb git log [OPTIONS]`

- `--n`: 
- data: `{entries:[{hash,date,author,subject,tags:[]}]}`

### wb git remote

origin の URL を表示・変更

`wb git remote [OPTIONS]`

- `--set`: 新しい URL（git remote set-url origin <URL>）
- data: `{url, changed}`

### wb git web

GitHub をブラウザで開く（gh repo view --web）

`wb git web [OPTIONS]`

- data: `{command, output, dry_run} / git tag 名前なし: {suggestions:[]}`

### wb git create

GitHub にリポジトリを作って push（gh repo create）

`wb git create [OPTIONS]`

- `--public`: 公開にする（省略時は非公開）
- data: `{command, output, dry_run} / git tag 名前なし: {suggestions:[]}`

### wb git diff

1ファイルの差分

`wb git diff [OPTIONS] <PATH>`

- `<path>`（必須）: 
- data: `{path, untracked, diff}`

### wb git button

追加したボタンを実行する

`wb git button [OPTIONS] <LABEL>`

- `<label>`（必須）: 
- `--yes`: 確認が必要なボタンを実行する
- data: `{command, output, dry_run} / git tag 名前なし: {suggestions:[]}`

### wb git add-button

ボタンを追加する（hub.toml、--global なら config.toml）

`wb git add-button [OPTIONS] --label <LABEL> --run <RUN>`

- `--label`（必須）: 
- `--run`（必須）: 
- `--confirm`: 実行前に確認を出す
- `--global`: 全製品共通（config.toml）に追加
- data: `{file, button:{label,run,confirm}}`

### wb ignore list

区切りごとの一覧と、各行で無視されているファイル数

`wb ignore list [OPTIONS]`

- data: `{path, sections:[{title, lines:[{line,text,is_pattern,comment?,count}]}]}`

### wb ignore add

「自分で追加」区切りにパターンを足す

`wb ignore add [OPTIONS] <PATTERN>`

- `<pattern>`（必須）: 
- `--comment`: 説明（前の行にコメントとして入る）
- data: `{pattern, changed, actions}`

### wb ignore why

なぜ無視されているか（どの .gitignore の何行目か）

`wb ignore why [OPTIONS] <PATH>`

- `<path>`（必須）: 
- data: `{path, ignored, hit:{path,source,line,pattern}|null, message}`

### wb ls

フォルダ直下の一覧（無視されているものは理由付き）

`wb ls [OPTIONS] [DIR]`

- `<dir>`: 
- data: `{dir, entries:[{name,path,is_dir,size,ignored?}]}`

### wb ctx

AI に渡す最小限の前提（map.md、status.md、モジュールの公開API）

`wb ctx [OPTIONS] [MODULE]`

- `<module>`: 
- data: `{project, map, status, module, api:[]}`

### wb doctor

必要なツール・設定・規約違反（絶対パスなど）を調べる

`wb doctor [OPTIONS]`

- data: `{checks:[{level:ok|warn|error,name,message}], errors, warnings}`

### wb help

全コマンドの仕様（--json で機械向け、--md で Markdown）

`wb help [OPTIONS]`

- `--md`: Markdown で出力（docs/wb-cli.md と同じ）
- data: `この仕様`

