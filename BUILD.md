# Как собрать Ten Visuals

На этой машине `java.exe` не может создавать папки в `C:\Users` (сторонний фильтр
блокирует это молча), поэтому Gradle и Loom локально не работают. Ниже — рабочие
способы, от самого надёжного.

---

## Способ 1. GitHub Actions (собирает сервер GitHub, твоя машина не участвует)

Нужен бесплатный аккаунт GitHub. Сборка идёт на их Linux-сервере, готовый jar
скачивается файлом.

В проекте уже лежит `.github/workflows/build.yml` — он и собирает мод.

### Шаги

1. На github.com создай пустой репозиторий, например `tenvisuals`
   (без README и без .gitignore).

2. В папке проекта открой PowerShell и выполни (подставь свой логин):

```powershell
cd "D:\Games\deepseek-harness\default-workspace\tenvisuals"
git init
git add .
git commit -m "Ten Visuals"
git branch -M main
git remote add origin https://github.com/ТВОЙ_ЛОГИН/tenvisuals.git
git push -u origin main
```

3. При `push` GitHub спросит логин и пароль. **Пароль не подойдёт** — нужен токен:
   GitHub → Settings → Developer settings → Personal access tokens → Tokens (classic)
   → Generate new token → галочка `repo` → скопируй токен и вставь его вместо пароля.

4. Открой репозиторий на github.com → вкладка **Actions** → запустится сборка `build`
   (или нажми `workflow_dispatch` → Run workflow).

5. Когда сборка станет зелёной, зайди в неё → внизу блок **Artifacts** →
   скачай `tenvisuals-jar`. Внутри `tenvisuals-1.0.0.jar` — это и есть мод.

6. Положи jar в `%APPDATA%\.minecraft\mods` рядом с Fabric API.

Если сборка покраснеет — открой её, там будет лог Java-компилятора с номером
строки. Это уже обычные ошибки кода, они правятся быстро.

---

## Способ 2. Другой компьютер или виртуальная машина

Копируешь всю папку проекта (без `toolchain`, `.gradle*`), на той машине:

- установлен JDK 21,
- двойной клик по `build.cmd`.

Скрипт сам подставит JDK, соберёт jar и скопирует его в `.minecraft\mods`.

---

## Способ 3. Локально на этой машине (если хочется попробовать ещё раз)

Двойной клик по `build.cmd`. Скрипт теперь пробует собирать на `D:\Games\tenvisuals-build`,
а не в профиле, — там фильтр может не сработать.

Если снова `BUILD FAILED`, пришли блок `--- likely cause ---`: там будет видно,
на каком именно шаге Gradle упёрся.

---

## Что нужно игре

| Компонент | Версия |
| --- | --- |
| Minecraft | 1.21.4 |
| Fabric Loader | 0.16.14+ |
| Fabric API | 0.114.0+1.21.4 (у тебя уже стоит 0.119.4) |
| Java | 21 |

Открыть меню клиента — **Right Shift**.