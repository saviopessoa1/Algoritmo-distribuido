import java.util.*;
import java.util.function.*;

public class Processo {
    public enum Estado {LIVRE, AGUARDANDO, REGIAO_CRITICA}

    public record Pedido(long tempo, int id) implements Comparable<Pedido> {
        public int compareTo(Pedido p) {
            int c = Long.compare(tempo, p.tempo);
            return c != 0 ? c : Integer.compare(id, p.id);
        }
    }

    public record Mensagem(String tipo, int origem, int destino, long relogio, Pedido pedido) {
    }

    public record Resumo(Estado estado, long relogio, Pedido pedido, Set<Integer> aguardando, Set<Integer> adiadas,
                         long mensagens) {
    }

    private record Chave(int origem, String tipo, Pedido pedido) {
    }

    private final int id;
    private final Set<Integer> pares;
    private final Consumer<Mensagem> enviar;
    private final Consumer<String> log;
    private long relogio, mensagens;
    private Estado estado = Estado.LIVRE;
    private Pedido pedido;
    private final Set<Integer> aguardando = new TreeSet<>();
    private final Map<Integer, Pedido> adiadas = new TreeMap<>();
    private final Set<Chave> vistos = new HashSet<>();

    public Processo(int id, Set<Integer> pares, Consumer<Mensagem> enviar, Consumer<String> log) {
        this.id = id;
        this.pares = new TreeSet<>(pares);
        this.enviar = enviar;
        this.log = log;
        if (id < 1 || pares.isEmpty() || pares.contains(id) || pares.stream().anyMatch(p -> p < 1))
            throw new IllegalArgumentException("Participantes inválidos");
    }

    private void emitir(int destino, String tipo, Pedido p) {
        Mensagem m = new Mensagem(tipo, id, destino, ++relogio, p);
        mensagens++;
        log.accept("ENVIO " + tipo + " → P" + destino + " | relógio=" + relogio + " | pedido=" + p);
        enviar.accept(m);
    }

    public synchronized boolean solicitar() {
        if (estado != Estado.LIVRE) return false;
        pedido = new Pedido(++relogio, id);
        estado = Estado.AGUARDANDO;
        aguardando.addAll(pares);
        log.accept("Solicitação criada: " + pedido);
        for (int par : pares) emitir(par, "REQUEST", pedido);
        entrar();
        return true;
    }

    private void entrar() {
        if (estado == Estado.AGUARDANDO && aguardando.isEmpty()) {
            estado = Estado.REGIAO_CRITICA;
            log.accept("ENTROU na região crítica.");
        }
    }

    public synchronized void receber(Mensagem m) {
        if (!pares.contains(m.origem()) || m.destino() != id || m.relogio() < 1 || m.pedido() == null || m.pedido().tempo() < 1 || (!m.tipo().equals("REQUEST") && !m.tipo().equals("OK")) || m.pedido().id() != (m.tipo().equals("REQUEST") ? m.origem() : id))
            throw new IllegalArgumentException("Mensagem inválida");
        if (!vistos.add(new Chave(m.origem(), m.tipo(), m.pedido()))) return;
        relogio = Math.max(relogio, m.relogio()) + 1;
        log.accept("RECEBE " + m.tipo() + " ← P" + m.origem() + " | relógio=" + relogio + " | pedido=" + m.pedido());
        if (m.tipo().equals("REQUEST")) {
            if (estado == Estado.REGIAO_CRITICA || (estado == Estado.AGUARDANDO && pedido.compareTo(m.pedido()) < 0)) {
                adiadas.put(m.origem(), m.pedido());
                log.accept("OK para P" + m.origem() + " adiado.");
            } else emitir(m.origem(), "OK", m.pedido());
        } else if (estado == Estado.AGUARDANDO && pedido.equals(m.pedido())) {
            aguardando.remove(m.origem());
            entrar();
        }
    }

    public synchronized boolean liberar() {
        if (estado != Estado.REGIAO_CRITICA) return false;
        estado = Estado.LIVRE;
        pedido = null;
        log.accept("SAIU da região crítica.");
        for (var e : adiadas.entrySet()) emitir(e.getKey(), "OK", e.getValue());
        adiadas.clear();
        return true;
    }

    public synchronized Resumo resumo() {
        return new Resumo(estado, relogio, pedido, Set.copyOf(aguardando), Set.copyOf(adiadas.keySet()), mensagens);
    }
}
