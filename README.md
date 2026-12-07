# Ricart-Agrawala — IFBA (Java)

Requer JDK 17 ou superior. Sem bibliotecas externas. Interface Swing, comunicação TCP entre pares, relógio de Lamport, REQUEST/OK, ACK de transporte, PING/PONG e retransmissão. Protocolo binário Java (não interoperável com a versão Python JSON).

## Executar no Windows
Abra INICIAR.bat uma vez por processo. Alternativamente, na raiz: `javac -encoding UTF-8 -d bin src/*.java` e `java -cp bin Principal` (crie bin antes). Execute TESTAR.bat para os testes automatizados.

## Três processos locais
| ID | Porta | Pares |
|---|---|---|
| 1 | 5000 | 2,127.0.0.1,5001;3,127.0.0.1,5002 |
| 2 | 5001 | 1,127.0.0.1,5000;3,127.0.0.1,5002 |
| 3 | 5002 | 1,127.0.0.1,5000;2,127.0.0.1,5001 |

Inicie todos, teste TCP, solicite P1, espere entrar, solicite P2, espere os registros, solicite P3, libere P1 e depois cada processo autorizado. Para falha, com todos livres, pause P2, solicite P1, observe a espera e restaure P2.

## Dois computadores
Use IDs 1 e 2, portas 5000 e 5001. Em cada campo Pares informe ID,IPv4 do outro computador,porta do outro. Os IPv4 das interfaces ativas aparecem na interface; escolha Wi-Fi ou Ethernet, não WSL. Permita TCP no firewall somente na rede autorizada. Ambos devem usar a mesma lista de membros e a versão Java. Se a rede bloquear comunicação, o programa não contorna o bloqueio.

## Limites
Região crítica simulada, membros fixos, participantes confiáveis, sem autenticação ou persistência. Falhas temporárias são recuperáveis com retransmissão; falhas permanentes podem bloquear o progresso. Não reinicie um único nó durante uma sessão: encerre todos antes de recomeçar. ACK não é permissão. Não use em produção.
