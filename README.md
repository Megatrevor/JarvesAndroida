# Jarves Android

Assistente Android com reconhecimento de voz offline em português (Vosk).

## Modo de uso: apertar para falar
- O microfone permanece desligado enquanto o usuário não aciona o botão.
- Ao tocar em **FALAR COM JARVES**, o app solicita permissão se necessário e inicia uma captura de voz.
- O Vosk processa uma fala; quando reconhece o comando, a gravação é encerrada.
- Jarves executa o comando e responde usando síntese de voz em português.
- Depois da resposta, o serviço é encerrado e o microfone permanece desligado.
- Para um novo comando, o usuário toca no botão novamente.

## Comandos disponíveis
- Perguntar as horas.
- Abrir WhatsApp, YouTube, Instagram e Facebook.
- Abrir configurações do Android.
- Aumentar, diminuir ou silenciar o volume.
- Iniciar chamadas, se a permissão de chamadas tiver sido concedida.

## Privacidade e permissões
O aplicativo não inicia reconhecimento de voz automaticamente na abertura e não mantém escuta contínua. A permissão de microfone é solicitada quando o usuário tenta usar o botão de voz. O reconhecimento é feito localmente com o modelo Vosk incluído nos assets do aplicativo.

## Compilação
O workflow do GitHub Actions gera o APK debug. A compilação aprovada não substitui o teste em um aparelho Android real.
