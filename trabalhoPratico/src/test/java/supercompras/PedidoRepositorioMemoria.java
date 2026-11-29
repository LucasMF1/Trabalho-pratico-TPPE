package supercompras;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;


// Repositório em memória para isolar os testes do banco H2.

final class PedidoRepositorioMemoria implements PedidoRepositorio {

    private final List<Pedido> pedidos = new ArrayList<>();

    @Override
    public void salvar(Pedido pedido) {
        pedidos.add(pedido);
    }

    @Override
    public List<Pedido> buscarPorComprador(String compradorId) {
        return pedidos.stream()
                .filter(pedido ->
                    pedido.getCompradorId().equals(compradorId))
                .collect(Collectors.toList());
    }

    List<Pedido> getPedidosSalvos() {
        return new ArrayList<>(pedidos);
    }
}
