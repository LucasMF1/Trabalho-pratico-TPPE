package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;


import org.junit.Test;

/**
 * RN 10 - Encerramento de Rodadas e Falhas de persistência
 * fecharRodada() sem listas deve lançar IllegalStateException
 * 	Também inclui caso de chamada seguida de caminho feliz.
 * 
 * A falha de um pedido não deve impedir o salvamento dos demais pedidos
 * 
 * PersistenciaException é lançado caso haja falha de um dos salvamentos.
 * Mensagem deve conter protocolo e nome do mercado que falhou no salvamento
 * da compra confirmada.
 * 
 * Apenas uma exceção é lançada nesse caso. Outras exceções de salvamento
 * ficam suprimidas.
 * 
 * 
 */
public class RN10fimRodadaPersistenciaTest{
	
	private String geraSku(int id){
		String skuInicial = "LEI-";
		String skuFinal = Integer.toString(id);
		while(skuFinal.length() < 4) skuFinal = "0" + skuFinal;
		return skuInicial + skuFinal;
	}
	
	// fazer gerador de listas pra mercados mais decente
	// WARN: talvez quantidadeItens seja passado por referência, o que 
	// produziria comportamento completamente indesejado. Verificar!
	private void preencheMercado(MercadoFake m, int quantidadeItens){
		int precoCounter = 1; //ah yeah, this should overflow someday.
		while(quantidadeItens > 0){
			m.preco(geraSku(precoCounter), Integer.toString(precoCounter));
			precoCounter++;
			quantidadeItens--;
		}
		
	}
	
	private List<Mercado> geraMercados(int quantidadeMercados, int quantidadeItens){
		List<Mercado> mercados = new ArrayList<>();
		for(int i = 0; i < quantidadeMercados; i++){
			MercadoFake m = new MercadoFake("Mercado " + Integer.toString(i));
			m.frete(Integer.toString(i));
			preencheMercado(m, quantidadeItens);
		    mercados.add(m);
		}
		return mercados;
	}
	
	/* criaSistemaFalha:
	 * 
	 * cria um objeto SistemaCompras com uma determinada quantidade de mercados e 
	 * cada mercado com uma determinada quantidade de itens.
	 * 
	 * SistemaCompras receberá PersistenciaException sempre que o número de pedidos registrado
	 * for divisível pela quantidade de Itens por mercado.
	 * 
	 * Mantenha o seguinte em mente ao utilizar a função: 
	 * 1. Passar uma quantidade de itens menor que 2 desabilita a funcionalidade de erros
	 * do objeto RepositorioMemoriaFalho (0/2 = 1/2 = 0). 
	 * 
	 * 2. Quantidades negativas pode gerar comportamento não documentado.
	 * */	
	private SistemaCompras criaSistemaFalha(int quantidadeMercados, int quantidadeItens){
		List<Mercado> mercados = geraMercados(quantidadeMercados, quantidadeItens);
		int mod = quantidadeItens > 1 ? quantidadeItens : 1;
		SistemaCompras s = new SistemaCompras(mercados, new RepositorioMemoriaFalho(mod));
		return s;
	}
	
	private SistemaCompras criaSistemaFalhaUnica(int quantidadeMercados, int quantidadeItens){
		List<Mercado> mercados = geraMercados(quantidadeMercados, quantidadeItens);
		SistemaCompras s = new SistemaCompras(mercados, new RepositorioMemoriaFalhaUnica());
		return s;
	}

	@Test(expected = IllegalStateException.class)
	public void semListaGeraEstadoIlegal() {
		SistemaCompras s = criaSistemaFalha(1,1);   
		s.fecharRodada();
	}
	
	@Test(expected = IllegalStateException.class)
	public void chamadaDuplaGeraEstadoIlegal() {
		SistemaCompras s = criaSistemaFalha(1,1);
		Map<String, Integer> compras = Map.ofEntries(
				Map.entry("LEI-0001", 4)
		);
		s.receberLista("ana", compras);
		s.fecharRodada();
		s.fecharRodada();
	}
	
	@Test
	public void falhaUmPedidoSalvaRestante(){
		SistemaCompras s = criaSistemaFalhaUnica(5,5);
		Map<String, Integer> compras = Map.ofEntries(
				Map.entry("LEI-0001", 4),
				Map.entry("LEI-0002", 4),
				Map.entry("LEI-0003", 4),
				Map.entry("LEI-0004", 4)
		);
		
		//ana deve receber uma falha instantanea no primeiro pedido.
		//restante deve ser registrado. 
		s.receberLista("ana", compras);
		//bia deve receber todos os seus pedidos intactos;
		s.receberLista("bia", compras); 
		
		PersistenciaException esperado = null;
		try{
			s.fecharRodada();
		} catch(PersistenciaException pe){
			esperado = pe;//ok! Comportamento esperado.
		}
		
		if(esperado == null) fail("Exceção PersistenciaException esperada do método"
				+ " fecharRodada não foi lançada.");
		
		assertEquals(compras, s.repo.buscarPorComprador("bia").get(0).getItens());
		assertEquals(0, s.repo.buscarPorComprador("ana").size());	
	}
	
	@Test
	public void falhaVariosPedidosGeraExcecaoUnica1(){
		SistemaCompras s = criaSistemaFalha(5,2);
		Map<String, Integer> compras = Map.ofEntries(
				Map.entry("LEI-0001", 4),
				Map.entry("LEI-0002", 4)
		);
		
		s.receberLista("ana", compras);
		s.receberLista("bia", compras);
		s.receberLista("cel", compras);
		s.receberLista("dia", compras);
		s.receberLista("ema", compras);
		
		//se apenas uma exceção for lançada, então um try catch deve funcionar perfeitamente.
		try{
			s.fecharRodada();
			fail("Exceção PersistenciaException esperada do método"
					+ " fecharRodada não foi lançada.");
		} catch(PersistenciaException pe){
			assertEquals(1, pe.getSuppressed().length);
		}
		
		assertEquals(compras, s.repo.buscarPorComprador("ana").get(0).getItens());
		assertEquals(0, s.repo.buscarPorComprador("bia").size());
		assertEquals(compras, s.repo.buscarPorComprador("cel").get(0).getItens());
		assertEquals(0, s.repo.buscarPorComprador("dia").size());
		assertEquals(compras, s.repo.buscarPorComprador("ema").get(0).getItens());
	}
	
	@Test
	public void falhaVariosPedidosGeraExcecaoUnica2(){
		SistemaCompras s = criaSistemaFalha(5,2);
		Map<String, Integer> compras = Map.ofEntries(
				Map.entry("LEI-0001", 4),
				Map.entry("LEI-0002", 4)
		);
		
		s.receberLista("ana", compras);
		s.receberLista("bea", compras); //fail -> thrown
		s.receberLista("clo", compras);
		s.receberLista("dia", compras); //fail -> sup
		s.receberLista("ema", compras);
		s.receberLista("fal", compras); //sup
		s.receberLista("gil", compras);
		s.receberLista("hil", compras); //sup
		
		
		
		//se apenas uma exceção for lançada, então um try catch deve funcionar perfeitamente.
		
		try{
			s.fecharRodada();
			fail("Exceção PersistenciaException esperada do método"
					+ " fecharRodada não foi lançada.");
		} catch(PersistenciaException pe){
			assertEquals(3, pe.getSuppressed().length);
		}
		
		assertEquals(0, s.repo.buscarPorComprador("ana").size());
		assertEquals(compras, s.repo.buscarPorComprador("bea").get(0).getItens());
		assertEquals(0, s.repo.buscarPorComprador("clo").size());
		assertEquals(compras, s.repo.buscarPorComprador("dia").get(0).getItens());
		assertEquals(0, s.repo.buscarPorComprador("ema").size());
		assertEquals(compras, s.repo.buscarPorComprador("fal").get(0).getItens());
		assertEquals(0, s.repo.buscarPorComprador("gil").size());
		assertEquals(compras, s.repo.buscarPorComprador("hil").get(0).getItens());
	}
	
	@Test
	public void falhaVariosPedidosGeraExcecaoUnica3(){
		SistemaCompras s = criaSistemaFalha(5,2);
		Map<String, Integer> compras = Map.ofEntries(
				Map.entry("LEI-0001", 4),
				Map.entry("LEI-0002", 4)
		);
		
		s.receberLista("ana", compras);
		s.receberLista("bea", compras); //fail -> thrown
		s.receberLista("clo", compras);
		s.receberLista("dia", compras); //fail -> sup
		s.receberLista("ema", compras);
		s.receberLista("fal", compras); //sup
		s.receberLista("gil", compras);
		s.receberLista("hil", compras); //sup
		s.receberLista("irm", compras);
		s.receberLista("jak", compras); //sup
		
		
		
		
		//se apenas uma exceção for lançada, então um try catch deve funcionar perfeitamente.
		try{
			s.fecharRodada();
			fail("Exceção PersistenciaException esperada do método"
					+ " fecharRodada não foi lançada.");
		} catch(PersistenciaException pe){
			assertEquals(4, pe.getSuppressed().length);
		}
		
		assertEquals(0, s.repo.buscarPorComprador("ana").size());
		assertEquals(compras, s.repo.buscarPorComprador("bea").get(0).getItens());
		assertEquals(0, s.repo.buscarPorComprador("clo").size());
		assertEquals(compras, s.repo.buscarPorComprador("dia").get(0).getItens());
		assertEquals(0, s.repo.buscarPorComprador("ema").size());
		assertEquals(compras, s.repo.buscarPorComprador("fal").get(0).getItens());
		assertEquals(0, s.repo.buscarPorComprador("gil").size());
		assertEquals(compras, s.repo.buscarPorComprador("hil").get(0).getItens());
		assertEquals(0, s.repo.buscarPorComprador("irm").size());
		assertEquals(compras, s.repo.buscarPorComprador("jak").get(0).getItens());
	}
}
