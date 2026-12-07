import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

public class Rede implements AutoCloseable {
    private final int id;
    private final Map<Integer, InetSocketAddress> pares;
    private final Map<Integer, BlockingQueue<Processo.Mensagem>> filas = new HashMap<>();
    private final Consumer<String> log;
    private final ServerSocket servidor;
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r);
        t.setDaemon(true);
        return t;
    });
    private volatile boolean fechado, pausado;
    public final Processo processo;

    public Rede(int id, int porta, Map<Integer, InetSocketAddress> pares, Consumer<String> log) throws IOException {
        this.id = id;
        this.pares = Map.copyOf(pares);
        this.log = log;
        for (int p : pares.keySet()) filas.put(p, new LinkedBlockingQueue<>());
        processo = new Processo(id, pares.keySet(), m -> filas.get(m.destino()).add(m), log);
        servidor = new ServerSocket();
        try {
            servidor.setReuseAddress(true);
            servidor.bind(new InetSocketAddress("0.0.0.0", porta));
        } catch (IOException e) {
            servidor.close();
            throw e;
        }
        executor.execute(this::escutar);
        for (int p : pares.keySet()) executor.execute(() -> trabalhar(p));
        log.accept("P" + id + " escutando TCP na porta " + porta());
    }

    public int porta() {
        return servidor.getLocalPort();
    }

    public boolean pausado() {
        return pausado;
    }

    public void alternarFalha() {
        pausado = !pausado;
        log.accept(pausado ? "Rede simulada interrompida. Estado preservado." : "Comunicação restaurada.");
    }

    private void escutar() {
        while (!fechado) try {
            Socket s = servidor.accept();
            executor.execute(() -> atender(s));
        } catch (IOException | RejectedExecutionException e) {
            if (!fechado) log.accept("Erro de escuta: " + e.getMessage());
            break;
        }
    }

    private void atender(Socket s) {
        try (s) {
            s.setSoTimeout(2000);
            if (pausado || fechado) return;
            var in = new DataInputStream(s.getInputStream());
            var out = new DataOutputStream(s.getOutputStream());
            String tipo = in.readUTF();
            int origem = in.readInt(), destino = in.readInt();
            if (!pares.containsKey(origem) || destino != id) return;
            if (tipo.equals("PING")) out.writeUTF("PONG");
            else {
                long relogio = in.readLong();
                var pedido = new Processo.Pedido(in.readLong(), in.readInt());
                if (pausado || fechado) return;
                processo.receber(new Processo.Mensagem(tipo, origem, destino, relogio, pedido));
                out.writeUTF("ACK");
            }
            out.writeInt(id);
            out.flush();
        } catch (IOException | IllegalArgumentException e) {/* Sem ACK: remetente tenta novamente. */}
    }

    private void trocar(int destino, String tipo, Processo.Mensagem m, String resposta) throws IOException {
        if (pausado || fechado) throw new IOException("Rede indisponível");
        try (Socket s = new Socket()) {
            s.connect(pares.get(destino), 1500);
            s.setSoTimeout(2000);
            var out = new DataOutputStream(s.getOutputStream());
            var in = new DataInputStream(s.getInputStream());
            out.writeUTF(tipo);
            out.writeInt(id);
            out.writeInt(destino);
            if (m != null) {
                out.writeLong(m.relogio());
                out.writeLong(m.pedido().tempo());
                out.writeInt(m.pedido().id());
            }
            out.flush();
            if (!in.readUTF().equals(resposta) || in.readInt() != destino) throw new IOException("Resposta inválida");
        }
    }

    private void trabalhar(int destino) {
        try {
            while (!fechado) {
                var m = filas.get(destino).take();
                boolean falhou = false;
                while (!fechado) {
                    try {
                        trocar(destino, m.tipo(), m, "ACK");
                        if (falhou) log.accept("Rede com P" + destino + " restabelecida; mensagem entregue.");
                        break;
                    } catch (IOException e) {
                        if (!falhou)
                            log.accept("FALHA com P" + destino + ": " + e.getMessage() + ". Reenviando; sem permissão automática.");
                        falhou = true;
                        Thread.sleep(1000);
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public void testar() {
        executor.execute(() -> {
            for (int p : new TreeSet<>(pares.keySet()))
                try {
                    trocar(p, "PING", null, "PONG");
                    log.accept("TESTE TCP P" + p + ": OK (PING/PONG).");
                } catch (IOException e) {
                    log.accept("TESTE TCP P" + p + ": FALHOU (" + e.getMessage() + ").");
                }
        });
    }

    public void close() {
        fechado = true;
        try {
            servidor.close();
        } catch (IOException ignored) {
        }
        executor.shutdownNow();
    }
}
