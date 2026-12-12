# Esporte VIP TV: documentação técnica

## Ambiente

- Kotlin, `minSdk 28`, `targetSdk 28`, `compileSdk 35`. Sem bibliotecas além do SDK Android (JUnit nos testes).
- Compilar e testar: `.\gradlew.bat testDebugUnitTest assembleDebug` (JDK 17). APK em `app\build\outputs\apk\debug\app-debug.apk`.
- Script de foco: `powershell -File tools\run-js-test.ps1` deve imprimir `PASS 35/35`.
- Testado em Fire TV Stick (Fire OS 7).

## Telas e arquivos

Pacote `br.pessoal.esportevip`, em `app/src/main/java/`.

| Arquivo | Função |
|---|---|
| `HomeActivity` | Central: página principal, favoritos, histórico, configurações |
| `BrowserActivity` | Única tela com WebView; teclas do controle, cursor, menu, erros |
| `SettingsActivity` | Preferências e proteções |
| `WebViewFactory` | Cria e configura a WebView; implementa a interface `WebHost` |
| `Guard` | Regras de proteção de navegação (funções puras) |
| `Store`, `Favorites`, `FavoriteIcons` | Dados locais, favoritos e ícones |
| `BackPolicy`, `MenuPress`, `CursorModel`, `FocusResult` | Lógica do controle remoto (funções puras) |
| `Voice` | Ditado por voz, só se o aparelho oferecer |
| `assets/spatialnav.js` | Foco por setas, regras de janela única e ditado, injetado em cada página |

A lógica de decisão fica em classes sem dependência do Android, com testes na JVM.

## Navegação e janela única

- Uma WebView por vez. `setSupportMultipleWindows(true)` faz todo pedido de janela passar por `onCreateWindow`, que sempre devolve `false`. Com `false` no ajuste, um pop-up substituiria a página atual. Se o pedido veio de um link tocado, o endereço é lido por `hitTestResult`, validado e carregado na mesma WebView.
- `spatialnav.js` troca `target` de links e formulários para `_self`, mantendo destinos que são quadros da página (player). `window.open` para o mesmo site abre aqui; para outro, segue ao bloqueio do app.
- Proteção em `Guard.check`: esquemas, endereços enganosos, sites bloqueados, redirecionamentos sem clique, letras imitadas, janelas novas, modo "somente confiáveis". Downloads, permissões e certificados inválidos são sempre recusados e registrados. O registro (50 itens) guarda só o nome do site.

## Favoritos

Dados em `SharedPreferences` (arquivo `app`, chave `favorites2`). Para dezenas de itens é suficiente, não adiciona biblioteca e usa pouca memória. DataStore exigiria AndroidX.

Cada favorito: `id` (UUID), `title`, `url`, `icon` (nome de PNG em `filesDir/favicons/`, opcional), `createdAt`. A posição é a ordem na lista. Formato: uma linha por favorito, campos separados por TAB. A chave antiga `favorites` (endereço TAB nome) é convertida na primeira leitura.

Regras (`UrlCheck`, testada):
- **Duplicados:** dois endereços são o mesmo destino se coincidem sem diferença de maiúsculas, `http`/`https`, porta padrão, `/` final, ordem de parâmetros e `#` vazio. `addFavorite` devolve `null` nesse caso.
- **Limpeza ao salvar:** remove `utm_*`, `fbclid`, `gclid`, `sid`, `PHPSESSID`, `jsessionid` e semelhantes.
- **Endereço temporário:** parâmetros como `token`, `signature`, `expires`, ou arquivo `.m3u8`, `.mp4`, `.ts` geram aviso. A pessoa escolhe entre salvar a página inicial do site, salvar mesmo assim ou cancelar.
- **Ícone:** o favicon que a página entrega (`onReceivedIcon`), reduzido a no máximo 96 px. Sem ele, o card mostra a inicial do nome sobre uma cor fixa por site. Não há seletor manual de imagem.

Na Home (`HomeActivity`):
- Card: OK abre; segurar OK abre "Abrir, Renomear, Mover, Excluir".
- Botão Menu: toque curto abre as Configurações (central, listas de canais e navegador); segurar no navegador abre o menu da página, onde fica "Ligar/desligar cursor".
- Mover: setas movem o card (esquerda e direita uma posição, cima e baixo uma linha de 4), OK ou Voltar terminam.
- Excluir pede confirmação e apaga o ícone.
- Favorito com endereço inválido mostra aviso com a opção de excluir. Destino fora do ar cai na tela de erro do navegador, com "Tentar de novo" e "Central".
- Salvar: no navegador, segure Menu e escolha "Adicionar aos favoritos" (primeiro item).

Abrir um favorito inicia `BrowserActivity` com o endereço; a Home fica por baixo e não existem duas WebViews ao mesmo tempo. Os sites dos favoritos contam como confiáveis para o `Guard`.

## Testes

- 37 testes unitários: regras de endereço e Voltar, tecla Menu, cursor, parser do script, armazenamento, proteção, favoritos.
- Persistência após reinício é testada reabrindo o `Store` sobre o mesmo armazenamento.
- Não automatizado, só no Fire TV: foco visual, reordenação com o controle, vídeo, tela cheia, destino fora do ar.

## Limitações conhecidas

- Foco por setas não alcança iframes de outro domínio; nesses casos o cursor (segurar Menu > "Ligar/desligar cursor") faz o toque.
- Alexa: o botão do microfone é do sistema e não pode ser interceptado. O ditado depende de o aparelho oferecer um reconhecedor de voz.
- Lista de sites bloqueados começa vazia; a pessoa bloqueia pelo menu.

## Favorito que reabre o canal, tela cheia por atalho e camada invisível

- **Favorito com ação**: sites que montam tudo numa página só (o endereço nunca muda) não têm link por canal. O script guarda os últimos cliques (até 3, nos últimos 3 min) em `__tvNav.lastAction()`. Ao salvar, o favorito guarda esses passos (campo `action`, 6ª coluna do `favorites2`). Ao abrir, o app carrega a página e reproduz cada passo com `__tvNav.replay()`, esperando o item aparecer. O mesmo endereço com ações diferentes conta como favoritos diferentes. Limite: se o site mudar a lista, o passo não é achado e o app só deixa a página aberta.
- **Tela cheia por atalho**: botão avançar (`KEYCODE_MEDIA_FAST_FORWARD`) ou menu "Tela cheia do vídeo". `__tvNav.fullscreen()` acha o maior vídeo (ou quadro incorporado) e o estica sobre a janela com CSS, porque `requestFullscreen` exige gesto do usuário e não funciona via `evaluateJavascript`. Voltar sai da tela cheia. OK pausa/retoma enquanto está em tela cheia.
- **Camada invisível**: quadros fixos, transparentes e do tamanho da tela (usados por anúncios para capturar o primeiro clique) são removidos pelo script.
- **Avisos**: bloqueios por esquema (`intent:`) e redirecionamento viram aviso rápido em vez de caixa de diálogo, para não interromper quem assiste. Seguem registrados no log.
- Testado no Fire Stick real (AFTSS): salvar, reabrir pela central (canal toca sozinho), tela cheia e Back.

## Visual (central, configurações, caixas)

- Tema escuro com degradê (`bg_app`), paleta em `Palette` (`Ui.kt`), destaque amarelo no foco, cantos arredondados e leve aumento do item focado.
- Central: destaque grande `heroButton`, títulos de seção `sectionTitle`, cartões de favorito 156 dp.
- `TvDialog.kt`: caixa de diálogo própria. O `AlertDialog` do Fire OS ocupa a altura toda e ignora o tema, então o conteúdo é desenhado pelo app (lista, mensagem, botões, mesma API de `Builder`).

## Outros favoritos (catálogo de canais)

- `assets/canais.json`: 995 canais do site, em 24 grupos (região, categoria, subgrupo), extraídos da página (`li.canal`). Cada canal guarda o trecho do `onclick` que o identifica. Categorias que não usam `li.canal` (streaming, federações, YouTube) ficaram de fora. Se o site mudar, o arquivo precisa ser gerado de novo.
- Central: seção "Outros favoritos" com os grupos; `ChannelsActivity` lista os canais do grupo. Ao escolher, o navegador abre a página inicial do site e repete dois passos: o canal e a primeira fonte (passo `OPT`: a primeira opção que não exige proxy), depois entra em tela cheia sozinho.
- Teste: `CatalogTest` (usa `org.json:json` só nos testes, pois o do Android é vazio na JVM).

## Logos dos canais (só no app)

- O site não é alterado.
- No site as logos são sprites CSS (5 folhas `grade-*.png`, guardadas em `tools/logos/src`). `node tools/logos/build.js` apaga o fundo branco e a grade (preenchimento a partir da borda de cada célula, então brancos internos ficam) e gera uma PNG transparente por logo em `assets/logo/<folha>_<x>_<y>.png`, mais o campo `l` em `assets/canais.json`. `chans.json` guarda a posição de cada canal na folha (extraída do site).
- Logos de tipografia (pouca cobertura, poucas cores) ficam brancas; logos preenchidas (mascotes, emblemas coloridos) mantêm as cores. Bordas sem halo branco (cor desmisturada do branco). Limiares em `FILL_COVER` e `FILL_HUES` no `build.js`.
- `Catalog.logo(context, nome)` carrega a PNG com cache LRU de 3 MB, esvaziado em `onTrimMemory`.
- Logos são marcas de terceiros, guardadas localmente para uso pessoal.

## Tela cheia sem borda preta

O player fica num iframe cujo vídeo é limitado a 854x480. Em tela cheia o iframe recebe `zoom` (não `transform`, que o vídeo do Fire TV ignora) com largura/altura divididas pelo fator.

## Anúncios e banner

- `AdFilter` (usado em `shouldInterceptRequest`) recusa em silêncio, antes de carregar, redes de anúncio/pop-under conhecidas e qualquer pedido da página principal (Referer = o site) para endereço fora da lista permitida. Quadros do player não são afetados. Registro em `logcat -s Anuncios`.
- `BrowserActivity.onBlocked` não mostra mais diálogo nem aviso; só o erro de certificado aparece. Tentativas de janela/redirecionamento ficam só no registro (`Protecao`).
- Logos: cores originais com fundo transparente; só preto/cinza viram branco (para não sumir no fundo escuro). Banner do Fire TV: `res/drawable-xhdpi/banner.png` (play amarelo).

## Visual e desempenho

- Tema: fundo azul quase preto sólido (`#070B14`), superfícies `#0E1523` com fio `#1C2740`; selecionado = contorno amarelo. Sem degradês.
- Release (`assembleRelease`): R8 + shrinkResources, assinado com a chave de debug (instalação manual). É o APK de `EsporteVIPTV.apk`. WebView não é depurável nesse build; para depurar use `assembleDebug`.

## Visual 2 e programação ("agora")

- Acento deixou de ser amarelo: branco azulado `#E6ECF8` (foco, ícones); textos secundários `#8190AB`/`#5F6E8A`. Home: cabeçalho com marca, botão principal, favoritos e "Outros favoritos" em cartões por grupo (logo, nome, quantidade), agrupados por região/categoria, com dois anéis decorativos (só traço).
- `EpgFetcher`: a lista de canais mostra o programa atual abaixo do nome. Carrega o site numa WebView escondida (ele assina os pedidos `api?epg=<tipo>&id=<guia>`), consulta cada guia (2º argumento de `iniciar(...)`, `Catalog.guide`) 3 por vez e se destrói ao terminar ou ao sair da tela. Anúncios cortados pelo `AdFilter` também aí. Regra do R8 para a ponte em `app/proguard-rules.pro`.
- Atenção: `adb uninstall` apaga favoritos e configurações. Para trocar de versão use `adb install -r` (debug e release usam a mesma chave).

## Abertura de canal sem mostrar o site

Ao abrir canal (lista ou favorito com ação), `BrowserActivity` põe uma tela escura (logo, nome do canal, rodinha e "Carregando…") por cima da WebView. Ela sai 2,5 s depois de o vídeo entrar em tela cheia, ou na hora se o canal não for achado/tela cheia falhar (o erro de página continua visível por cima).

## Qualidade máxima

`QualityFilter.kt` reescreve a lista de qualidades (HLS `.m3u8` ou DASH `.mpd`) na rede: sobra só a maior, então o player não tem como baixar a qualidade. Vale só para listas reconhecidas pela extensão no endereço. Testado num canal aberto (ficou em 1920x1080). Liga/desliga em Configurações > "Sempre qualidade máxima" (desligar se a internet travar).

## Capa na tela inicial

Para app instalado por fora, o launcher da Fire TV mostra o ícone (`mipmap-xxxhdpi/ic_app.png`, quadrado, com barras cinza nas laterais), não o banner. O launcher guarda a imagem antiga; para atualizar sem perder favoritos: `adb shell pm uninstall -k br.pessoal.esportevip` e instalar de novo (o `-k` mantém os dados; nunca usar sem ele).
