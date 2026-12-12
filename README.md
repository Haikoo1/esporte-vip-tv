<div align="center">

<img src="docs/img/capa.png" alt="Esporte VIP TV" width="480">

# Esporte VIP TV

**Seus canais no Fire TV Stick, direto no controle remoto. Sem mouse, sem pop-up, sem perrengue.**

![Fire TV](https://img.shields.io/badge/Fire%20TV-Fire%20OS%207-0E1523?style=for-the-badge&logo=amazonfiretv&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-18243D?style=for-the-badge&logo=kotlin&logoColor=white)
![Android](https://img.shields.io/badge/Android%209%2B-1C2740?style=for-the-badge&logo=android&logoColor=white)

</div>

---

## ✨ O que ele faz

| | |
|---|---|
| 📺 **Abre e já toca** | Escolheu o canal, aparece uma tela de carregamento e o vídeo entra em tela cheia. |
| 🚫 **Anúncio bloqueado** | Pop-ups e páginas de propaganda são barrados em silêncio. |
| 🔥 **Qualidade máxima** | O player recebe só a melhor resolução disponível. |
| 🗂️ **Canais organizados** | Separados por grupo, com logo e o que está passando agora. |
| ⭐ **Favoritos** | Salve, renomeie e reordene os seus. |
| 🪶 **Leve** | Pensado para o Stick de 1 GB de RAM. |

<div align="center">
<img src="docs/img/canais.png" alt="Lista de canais" width="49%">
<img src="docs/img/config.png" alt="Configurações" width="49%">
</div>

---

## 🚀 Instalação

Leva uns minutos e você só faz uma vez.

### Você vai precisar

- Um Fire TV Stick (testado no Full HD de 3ª geração)
- Um computador na **mesma rede Wi-Fi** do Stick
- [Android Studio](https://developer.android.com/studio) (já traz o SDK e o `adb`)
- [JDK 17](https://adoptium.net/temurin/releases/?version=17)
- [Git](https://git-scm.com/downloads)

> Os comandos abaixo são para Windows (PowerShell). No Mac ou Linux, troque `.\gradlew.bat` por `./gradlew`.

### 1️⃣ Libere o modo desenvolvedor no Stick

1. Abra **Configurações → Minha Fire TV → Sobre**
2. Clique **7 vezes** em cima do nome do aparelho
3. Volte e abra **Opções do desenvolvedor**
4. Ligue a **Depuração ADB**

### 2️⃣ Anote o IP do Stick

Em **Configurações → Minha Fire TV → Sobre → Rede**. É algo como `192.168.0.50`.

### 3️⃣ Baixe e compile o app

```powershell
git clone https://github.com/Haikoo1/esporte-vip-tv.git
```

```powershell
cd esporte-vip-tv
```

Abra a pasta no Android Studio uma vez e espere ele terminar de sincronizar (isso configura o SDK). Depois:

```powershell
.\gradlew.bat assembleRelease
```

O app pronto fica em `app\build\outputs\apk\release\app-release.apk`.

### 4️⃣ Mande para a TV

Entre na pasta do `adb`:

```powershell
cd $env:LOCALAPPDATA\Android\Sdk\platform-tools
```

Conecte, trocando pelo IP do seu Stick:

```powershell
.\adb.exe connect 192.168.0.50:5555
```

Na TV vai aparecer um aviso: marque **Sempre permitir** e confirme.

Instale, trocando o caminho pelo da pasta onde você clonou o projeto:

```powershell
.\adb.exe install -r "C:\caminho\esporte-vip-tv\app\build\outputs\apk\release\app-release.apk"
```

Apareceu `Success`? Pronto! 🎉 O app está em **Seus aplicativos e jogos**.

---

## 🎮 Controle remoto

| Botão | O que faz |
|---|---|
| **Setas** | Navega |
| **OK** | Abre / clica (no vídeo em tela cheia: pausa e volta) |
| **Segurar OK** num favorito | Abrir, renomear, mover ou excluir |
| **⏩ Avançar** | Tela cheia do vídeo |
| **⏯️ Play/Pause** | Pausa e volta |
| **↩️ Voltar** | Volta (três toques seguidos saem de páginas que prendem) |
| **☰ Menu** | Configurações |
| **Segurar ☰ Menu** (no site ou vídeo) | Menu da página: favoritar, recarregar, zoom, cursor |

> 💡 Algum botão do site não responde às setas? Segure **Menu** e escolha **Ligar/desligar cursor**.

---

## 🛠️ Deu ruim?

<details>
<summary><b>O <code>adb connect</code> não conecta</b></summary>

Confira se o computador e o Stick estão na mesma rede, se a Depuração ADB está ligada e se o IP não mudou.
</details>

<details>
<summary><b>Aparece <code>unauthorized</code></b></summary>

Olhe a TV e aceite o aviso de depuração. Depois rode o `adb connect` de novo.
</details>

<details>
<summary><b>O vídeo está travando</b></summary>

Abra as Configurações (botão Menu) e desligue **Sempre qualidade máxima**.
</details>

<details>
<summary><b>O ícone na tela inicial tem bordas cinzas</b></summary>

É normal: o Fire TV mostra assim os apps instalados por fora da loja.
</details>

<details>
<summary><b>Quero atualizar o app</b></summary>

Rode `git pull`, compile de novo e repita o `adb install -r`. Seus favoritos continuam lá. Não desinstale antes, senão eles somem.
</details>

---

## 📚 Para quem quer fuçar

Detalhes de cada parte do código: [documentação técnica](docs/documentacao-tecnica.md).

---

## ⚠️ Aviso

Projeto pessoal e não oficial. O app é um navegador adaptado para TV: **não hospeda nem transmite conteúdo** e não contorna DRM, login ou bloqueio regional. O endereço inicial pode ser trocado nas Configurações. Nomes e logos de canais pertencem aos seus donos. Use por sua conta e respeite as leis do seu país.
