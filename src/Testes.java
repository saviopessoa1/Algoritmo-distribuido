import java.net.*;
import java.util.*;
import java.util.function.BooleanSupplier;

public class Testes {
    static void verificar(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
    }

    static void aguardar(BooleanSupplier cond) throws Exception {
        long fim = System.nanoTime() + 8_000_000_000L;
        while (!cond.getAsBoolean()) {
            if (System.nanoTime() > fim) throw new AssertionError("Tempo esgotado");
            Thread.sleep(20);
        }
    }

    static boolean critica(Rede r) {
        return r.processo.resumo().estado() == Processo.Estado.REGIAO_CRITICA;
    }

    static int porta() throws Exception {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        }
    }

    static Map<Integer, InetSocketAddress> pares(int id, int[] portas) {
        var m = new HashMap<Integer, InetSocketAddress>();
        for (int i = 0; i < portas.length; i++)
            if (i + 1 != id) m.put(i + 1, new InetSocketAddress("127.0.0.1", portas[i]));
        return m;
    }

    public static void main(String[] args) throws Exception {
        var fila = new ArrayDeque<Processo.Mensagem>();
        var p1 = new Processo(1, Set.of(2), fila::add, s -> {
        });
        var p2 = new Processo(2, Set.of(1), fila::add, s -> {
        });
        p1.solicitar();
        p2.solicitar();
        while (!fila.isEmpty()) {
            var m = fila.remove();
            (m.destino() == 1 ? p1 : p2).receber(m);
        }
        verificar(p1.resumo().estado() == Processo.Estado.REGIAO_CRITICA && p2.resumo().estado() == Processo.Estado.AGUARDANDO, "Desempate");
        p1.liberar();
        var ok = fila.remove();
        p2.receber(ok);
        p2.receber(ok);
        verificar(p2.resumo().estado() == Processo.Estado.REGIAO_CRITICA, "Liberação");
        System.out.println("OK - empate de Lamport, desempate por ID e duplicatas");
        int[] ps = {porta(), porta(), porta()};
        while (ps[0] == ps[1] || ps[0] == ps[2] || ps[1] == ps[2]) ps = new int[]{porta(), porta(), porta()};
        try (var a = new Rede(1, ps[0], pares(1, ps), s -> {
        }); var b = new Rede(2, ps[1], pares(2, ps), s -> {
        }); var c = new Rede(3, ps[2], pares(3, ps), s -> {
        })) {
            a.processo.solicitar();
            aguardar(() -> critica(a));
            b.processo.solicitar();
            aguardar(() -> b.processo.resumo().aguardando().equals(Set.of(1)));
            c.processo.solicitar();
            aguardar(() -> c.processo.resumo().aguardando().equals(Set.of(1, 2)));
            verificar(!critica(b) && !critica(c), "Exclusão");
            a.processo.liberar();
            aguardar(() -> critica(b));
            verificar(!critica(c), "Exclusão após liberação");
            b.processo.liberar();
            aguardar(() -> critica(c));
            c.processo.liberar();
            System.out.println("OK - disputa e liberação de três processos via TCP");
            b.alternarFalha();
            a.processo.solicitar();
            aguardar(() -> a.processo.resumo().aguardando().equals(Set.of(2)));
            Thread.sleep(1300);
            verificar(!critica(a), "Falha não concede permissão");
            b.alternarFalha();
            aguardar(() -> critica(a));
            a.processo.liberar();
            System.out.println("OK - falha de rede e retransmissão via TCP");
        }
    }
}
