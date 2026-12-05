package supercompras;

import static org.junit.Assert.assertEquals;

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
public class RN10fimRodadaPersistencia {
	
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
	
	
	private SistemaCompras criaSistema(int quantidadeMercados, int quantidadeItens){
		List<Mercado> mercados = geraMercados(quantidadeMercados, quantidadeItens);
		//ao contrário de C++, acessa por referência por padrão!
		SistemaCompras s = new SistemaCompras(mercados, new RepositorioMemoriaFalho(quantidadeItens/2));
		return s;
	}

	@Test(expected = IllegalStateException.class)
	public void semListaGeraEstadoIlegal() {
		SistemaCompras s = criaSistema(1,1);
		s.fecharRodada();
	}
	

}
