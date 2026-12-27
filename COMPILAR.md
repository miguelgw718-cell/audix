# Manual de compilação do audix

## 1. Onde compilar
Ubuntu ou Debian (testado no Ubuntu 24.04).

No celular, use o Ubuntu dentro do Termux (este caminho não foi testado):

    pkg install proot-distro
    proot-distro install ubuntu
    proot-distro login ubuntu --termux-home

## 2. Instalar as ferramentas
Use `sudo` se não for root.

    apt update
    apt install -y git nodejs aapt dalvik-exchange zipalign apksigner \
      android-sdk-platform-23 android-framework-res default-jdk-headless

## 3. Baixar o código

    git clone https://github.com/miguelgw718-cell/audix.git
    cd audix

## 4. Testar os comandos

    node testes/testar.js

## 5. Definir a senha do keystore
Mínimo de 6 caracteres. O comando abaixo não mostra a senha na tela:

    read -rs AUDIX_KS_PASS && export AUDIX_KS_PASS

Para atualizar um app já instalado, copie o seu `audix.keystore` para a pasta do projeto e use a senha dele.
Sem o arquivo, o script cria um novo, e o APK não instala por cima do antigo.

## 6. Compilar

    sh compilar.sh

O resultado é o `audix.apk` na pasta do projeto.

## 7. Antes de publicar uma nova versão
Aumente `versionCode` e `versionName` no `AndroidManifest.xml`.
Nunca envie o `.keystore` para o repositório.

## Problemas comuns
- `defina AUDIX_KS_PASS`: volte ao passo 5.
- `keystore password was incorrect`: a senha não é a desse keystore.
- `command not found`: volte ao passo 2.
- Android recusa a atualização: o APK foi assinado com outro keystore.
