import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.net.*;
import java.util.*;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ConcurrentLinkedQueue;

public class Principal extends JFrame {
    private final JTextField id = new JTextField("1", 4), porta = new JTextField("5000", 6), pares = new JTextField("2,127.0.0.1,5001", 35);
    private final JButton iniciar = new JButton("Iniciar processo"), testar = new JButton("Testar TCP"), solicitar = new JButton("Solicitar acesso"), liberar = new JButton("Liberar recurso"), falha = new JButton("Simular falha de rede");
    private final JLabel estado = new JLabel("NÃO INICIADO", SwingConstants.CENTER), info = new JLabel("Configure os participantes.");
    private final JTextArea logs = new JTextArea(10, 45);
    private final ConcurrentLinkedQueue<String> eventos = new ConcurrentLinkedQueue<>();
    private Rede rede;
    private final javax.swing.Timer timer;

    public Principal() {
        super("Ricart-Agrawala | IFBA");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(490, 490));
        JPanel raiz = new JPanel(new BorderLayout(0, 10));
        raiz.setBorder(new EmptyBorder(14, 14, 14, 14));
        setContentPane(raiz);
        JPanel topo = new JPanel();
        topo.setLayout(new BoxLayout(topo, BoxLayout.Y_AXIS));
        JLabel titulo = new JLabel("RICART–AGRAWALA");
        titulo.setFont(titulo.getFont().deriveFont(Font.BOLD, 23f));
        topo.add(titulo);
        topo.add(new JLabel("IFBA • Sistemas Distribuídos | TCP entre pares"));
        JPanel config = new JPanel(new GridLayout(0, 1, 0, 4));
        config.setBorder(BorderFactory.createTitledBorder("Configuração de rede"));
        JPanel campos = new JPanel(new FlowLayout(FlowLayout.LEFT));
        campos.add(new JLabel("ID local"));
        campos.add(id);
        campos.add(new JLabel("Porta local"));
        campos.add(porta);
        config.add(campos);
        JLabel ips = new JLabel("IPv4: " + ipsLocais());
        ips.setToolTipText(ips.getText());
        config.add(ips);
        config.add(new JLabel("Pares: ID,IP,porta (separe vários por ;)"));
        config.add(pares);
        JPanel botoes = new JPanel(new FlowLayout(FlowLayout.LEFT));
        botoes.add(iniciar);
        botoes.add(testar);
        config.add(botoes);
        topo.add(config);
        estado.setOpaque(true);
        estado.setForeground(Color.WHITE);
        estado.setBackground(new Color(100, 116, 139));
        estado.setFont(estado.getFont().deriveFont(Font.BOLD, 19f));
        estado.setBorder(new EmptyBorder(12, 0, 12, 0));
        topo.add(estado);
        topo.add(info);
        JPanel acoes = new JPanel(new FlowLayout(FlowLayout.LEFT));
        acoes.add(solicitar);
        acoes.add(liberar);
        acoes.add(falha);
        topo.add(acoes);
        topo.add(new JLabel("Região crítica simulada: libere o recurso manualmente."));
        raiz.add(topo, BorderLayout.NORTH);
        logs.setEditable(false);
        logs.setLineWrap(true);
        logs.setWrapStyleWord(true);
        logs.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        logs.setBackground(new Color(16, 24, 39));
        logs.setForeground(new Color(226, 232, 240));
        JScrollPane scroll = new JScrollPane(logs);
        scroll.setBorder(BorderFactory.createTitledBorder("Registro de mensagens"));
        raiz.add(scroll, BorderLayout.CENTER);
        testar.setEnabled(false);
        solicitar.setEnabled(false);
        liberar.setEnabled(false);
        falha.setEnabled(false);
        iniciar.addActionListener(e -> iniciar());
        testar.addActionListener(e -> rede.testar());
        solicitar.addActionListener(e -> rede.processo.solicitar());
        liberar.addActionListener(e -> rede.processo.liberar());
        falha.addActionListener(e -> {
            rede.alternarFalha();
            falha.setText(rede.pausado() ? "Restaurar comunicação" : "Simular falha de rede");
        });
        timer = new javax.swing.Timer(100, e -> atualizar());
        timer.start();
        addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) {
                if (rede != null && JOptionPane.showConfirmDialog(Principal.this, "Encerrar? Os outros processos podem ficar bloqueados. Reinicie todos para nova sessão.", "Encerrar", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION)
                    return;
                timer.stop();
                if (rede != null) rede.close();
                dispose();
            }
        });
        setSize(740, 650);
        setLocationByPlatform(true);
    }

    private static String ipsLocais() {
        try {
            var lista = new ArrayList<String>();
            var interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                var n = interfaces.nextElement();
                if (!n.isUp() || n.isLoopback()) continue;
                var end = n.getInetAddresses();
                while (end.hasMoreElements()) {
                    var a = end.nextElement();
                    if (a instanceof Inet4Address) lista.add(n.getDisplayName() + ": " + a.getHostAddress());
                }
            }
            return lista.isEmpty() ? "consulte ipconfig" : String.join(" | ", lista);
        } catch (SocketException e) {
            return "consulte ipconfig";
        }
    }

    private void registrar(String s) {
        eventos.add("[" + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss.SSS")) + "] " + s);
    }

    private void iniciar() {
        try {
            int i = Integer.parseInt(id.getText().trim()), p = Integer.parseInt(porta.getText().trim());
            if (i < 1 || p < 1 || p > 65535) throw new IllegalArgumentException("ID ou porta inválidos");
            Map<Integer, InetSocketAddress> mapa = new TreeMap<>();
            for (String item : pares.getText().split(";")) {
                if (item.isBlank()) continue;
                String[] v = item.split(",", -1);
                if (v.length != 3) throw new IllegalArgumentException("Use ID,IP,porta");
                int pid = Integer.parseInt(v[0].trim()), pp = Integer.parseInt(v[2].trim());
                if (pid < 1 || pid == i || mapa.containsKey(pid) || pp < 1 || pp > 65535 || v[1].isBlank())
                    throw new IllegalArgumentException("Par inválido ou duplicado");
                var endereco = new InetSocketAddress(v[1].trim(), pp);
                if (endereco.isUnresolved()) throw new IllegalArgumentException("Endereço inválido: " + v[1]);
                mapa.put(pid, endereco);
            }
            rede = new Rede(i, p, mapa, this::registrar);
            id.setEnabled(false);
            porta.setEnabled(false);
            pares.setEnabled(false);
            iniciar.setEnabled(false);
            testar.setEnabled(true);
            falha.setEnabled(true);
            setTitle("Ricart-Agrawala | P" + i);
            registrar("Todos os nós devem usar a mesma lista de participantes.");
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, e.getMessage(), "Configuração", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void atualizar() {
        String s;
        while ((s = eventos.poll()) != null) {
            logs.append(s + "\n");
            logs.setCaretPosition(logs.getDocument().getLength());
        }
        if (rede == null) return;
        var r = rede.processo.resumo();
        estado.setText(r.estado() == Processo.Estado.REGIAO_CRITICA ? "REGIÃO CRÍTICA" : r.estado().name());
        estado.setBackground(switch (r.estado()) {
            case LIVRE -> new Color(71, 85, 105);
            case AGUARDANDO -> new Color(180, 83, 9);
            case REGIAO_CRITICA -> new Color(4, 120, 87);
        });
        info.setText("<html>Lamport: " + r.relogio() + " | Pedido: " + r.pedido() + " | Mensagens: " + r.mensagens() + "<br>Aguardando OK de: " + r.aguardando() + " | Adiadas: " + r.adiadas() + (rede.pausado() ? " | REDE OFF" : "") + "</html>");
        solicitar.setEnabled(r.estado() == Processo.Estado.LIVRE);
        liberar.setEnabled(r.estado() == Processo.Estado.REGIAO_CRITICA);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
            }
            new Principal().setVisible(true);
        });
    }
}
