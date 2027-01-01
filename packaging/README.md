# Distribuição do PO4 Desktop (app instalado)

O nome oficial do aplicativo desktop é **PO4**. Os comandos CLI (`kairu`, `kairu_Desk`) e as pastas de dados (`~/.local/share/kairu` e `~/.config/kairu`) continuam com o nome antigo por compatibilidade.

## O que o pacote entrega

- App auto-contido com **JRE 21 embutido**: amigo não precisa instalar Java nem Maven.
- Runtime jlink inclui explicitamente `java.sql`, `java.naming`, `jdk.charsets` e `jdk.localedata` (sem `java.sql` o SQLite morre no startup com `NoClassDefFoundError: java.sql.SQLException`; sem `jdk.localedata` datas por extenso saem em inglês).
- No Windows (`perUserInstall = true`): instala em `%LOCALAPPDATA%\Programs\PO4` **sem pedir admin/UAC**, cria atalho na Área de Trabalho e no Menu Iniciar (`PO4`), desinstala por "Adicionar ou remover programas".
- Ambiente forçado a `stable` no launcher (`-Dkairu.env=stable` em `jvmArgs` + build do core com `-P stable`).
- Single-instance por ambiente (`desktop.lock` dentro de `dataDir()`): segunda execução manda `show` por um socket local em `127.0.0.1` (porta gravada em `desktop.port`) e traz a janela já aberta para frente (desminimiza e foca), encerrando a duplicata. CLI não é afetado; `dev` e `stable` podem abrir ao mesmo tempo.
- Dados ficam na máquina do usuário, fora do pacote:
  - Windows: `C:\Users\<usuario>\.local\share\kairu\stable\` e `.config\kairu\stable\`
  - Linux: `~/.local/share/kairu/stable/` e `~/.config/kairu/stable/`
- Atualização por cima da anterior: `upgradeUuid` fixo no `desktop/build.gradle.kts`. **Regra:** nunca mude `upgradeUuid`; aumente `packageVersion` a cada release (`0.1.0` -> `0.1.1` etc.) para o Windows Installer tratar como upgrade e manter os dados.

## Trocar o ícone

```bash
./scripts/make-icon.sh caminho/para/icone.png   # ou .jpg / .svg
```

Gera `desktop/src/main/resources/icon.png` (512x512) e `icon.ico` (16 a 256 px) usados na janela, no menu Linux e no instalador/atalhos Windows. Depois rode o rebuild do pacote.

## 1. Mandar pros amigos no Windows (automático via GitHub Actions)

O workflow `.github/workflows/package-windows.yml` roda num runner `windows-latest` (obrigatório porque `jpackage` não cross-compila de Linux pra Windows e precisa do WiX 3).

Antes de publicar qualquer Release ele roda um **smoke test**: inicia o `PO4.exe` portátil com `user.home` temporário e espera 15s; se o processo morrer sozinho (ex.: classe/módulo faltando na JRE), o job falha e não publica Release quebrada.

### Por tag (recomendado)

```bash
git push origin desktop          # sobe o código + workflow
git tag v0.1.0
git push origin v0.1.0           # dispara build + publica GitHub Release
```

A Release `v0.1.0` (repo público -> download público sem login) recebe:
- `PO4-0.1.0.exe` — instalador (mandar esse pros amigos)
- `PO4-0.1.0-portable-win-x64.zip` — versão portátil (extrair e rodar `PO4.exe`, sem instalar)

Link direto para mandar no grupo:
`https://github.com/vinipet/kairu-native-clone/releases/latest`

Próximas versões: suba `0.1.1` na tag (`git tag v0.1.1 && git push origin v0.1.1`). O `packageVersion` do pacote é derivado automaticamente da tag.

### Por botão manual no GitHub

Actions → **Package Windows** → **Run workflow** → informa `version` (`0.1.0`), opcionalmente `publish_release = true`.
Observação: o botão "Run workflow" só aparece na interface quando o arquivo `.github/workflows/package-windows.yml` existe na **branch default** do repo. Disparo por tag funciona mesmo se o workflow só estiver na tag/branch enviada.

### Mensagem pronta pro amigo (aviso do SmartScreen)

Como o instalador não é assinado com certificado pago, o Windows mostra tela azul **"O Windows protegeu o computador"**. Não é vírus: é assinatura digital ausente. Instrução pro amigo:
1. Clicar em **"Mais informações"**.
2. Clicar em **"Executar assim mesmo"**.
3. Clicar em **"Next"** → **"Install"** → **"Finish"**.

## 2. Gerar instalador Windows num PC/VM Windows (local, sem CI)

Requer no Windows: JDK 21 completo (com `jpackage.exe`), Maven (`mvn`) e WiX 3.x (`candle.exe`).

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\package-windows.ps1 -Version 0.1.0 -Format exe
```

Saída copiada para `dist\windows\` (instalador `.exe` + `.zip` portátil). Use `-Format msi` ou `-Format all` se quiser `.msi` também.

## 3. Instalar como app no seu Linux local (script instalador local)

```bash
./scripts/install-linux-local.sh 0.1.0
```

- Builda `createDistributable` com JDK 21.
- Copia o bundle para `/opt/po4-<versao>` (sem apagar versões antigas) e atualiza o symlink `/opt/po4` de forma atômica.
- Instala `/usr/share/applications/po4.desktop` (`Name=PO4`, `StartupWMClass=PO4` — WM_CLASS real verificado via `xprop`) + ícone em vários tamanhos em hicolor com `icon-theme.cache` atualizado.
- Se existir a entrada antiga quebrada `/usr/share/applications/kairu.desktop`, move para `kairu.desktop.bak` (reversível) para não duplicar ícone no menu.
- Abre pelo menu de aplicativos ("PO4") ou `/opt/po4/bin/PO4`. Continua independente do `~/bin/kairu` (que aponta pro uber jar `kairu-desktop-linux-x64-1.0.0.jar` em `desktop/build/compose/jars/`).
