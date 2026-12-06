package supercompras;

/**
 * Dublê de repositório em memória que falha o salvamento de alguns pedidos,
 * para exercitar a RN-10 (falha de persistência durante o encerramento).
 *
 * A mensagem da falha é genérica de propósito: quem anexa o protocolo e o
 * nome do mercado à exceção final é o SistemaCompras, não o repositório.
 *
 * Falha a cada "intervalo"-ésimo salvamento; intervalo menor que 2 desliga a
 * falha. O contador é de instância, para não vazar estado entre os testes.
 */
class RepositorioMemoriaFalho extends RepositorioMemoria {

    private final int intervalo;
    private int salvamentos = 0;

    RepositorioMemoriaFalho(int intervalo) {
        this.intervalo = intervalo;
    }

    @Override
    public void salvar(Pedido pedido) throws PersistenciaException {
        salvamentos++;
        if (intervalo >= 2 && salvamentos % intervalo == 0) {
            throw new PersistenciaException("falha simulada de persistencia", new RuntimeException("io"));
        }
        salvos.add(pedido);
    }
}

/**
 * Dublê de repositório em memória que falha exatamente o primeiro salvamento
 * e salva todos os demais pedidos, para checar que a falha de um pedido não
 * impede o salvamento dos outros (RN-10).
 */
class RepositorioMemoriaFalhaUnica extends RepositorioMemoria {

    private boolean jaFalhou = false;

    @Override
    public void salvar(Pedido pedido) throws PersistenciaException {
        if (!jaFalhou) {
            jaFalhou = true;
            throw new PersistenciaException("falha simulada de persistencia", new RuntimeException("io"));
        }
        salvos.add(pedido);
    }
}
