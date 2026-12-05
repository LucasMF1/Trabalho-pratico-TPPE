package supercompras;


/** Dublê de repositório em memória para testar sem banco.
 *  Versão que lança ao menos uma exceção PersistenciaException
 *   durante salvamento para averiguar compleção da rn10
 *  
 *  mod < 1 desabilita leitura falha.
 *  Do contrário, falha em counters múltiplos da leitura.
 *  */
class RepositorioMemoriaFalho extends RepositorioMemoria{

    private int mod = 0;
    private int counter = 0; //i hate java so much its unreal
    RepositorioMemoriaFalho(int mod){ this.mod = mod;}
    
    void leituraDeveFalhar(Pedido pedido) throws PersistenciaException {
    	//counter%mod seems to cause arithexcept when mod = 0;
    	if(mod > 1)
	    	if(counter%mod == 0){
	    		throw new PersistenciaException(
	    			"Compra referente ao pedido de protocolo " +
	    			pedido.getProtocolo() + " e mercado " +
	    			pedido.getMercado()   + " nao foi salvo.",
	    			new RuntimeException()
	    		);
	    	};
    }
    
    @Override
    public void salvar(Pedido pedido) throws PersistenciaException {
    	counter++;
    	try{
    		leituraDeveFalhar(pedido);
    		salvos.add(pedido);
    	} catch( PersistenciaException pe){
    		throw pe; //if caught, throws. Double down and pass it to the next freak.
    	}
    	
    }
}

/** Dublê de repositório em memória para testar sem banco.
 *  Versão que lança EXATAMENTE uma ÚNICA exceção PersistenciaException
 *  durante salvamento para averiguar compleção da rn10
 *  
 *  */
class RepositorioMemoriaFalhaUnica extends RepositorioMemoria{
	
	private int falhou = 0;
    
    void leituraDeveFalhar(Pedido pedido) throws PersistenciaException {
    	if(falhou == 0){
    		falhou++;
    		throw new PersistenciaException(
    			"Compra referente ao pedido de protocolo " +
    			pedido.getProtocolo() + " e mercado " +
    			pedido.getMercado()   + " nao foi salvo.",
    			new RuntimeException()
    		);
    	};
    }
    
    @Override
    public void salvar(Pedido pedido) throws PersistenciaException {
    	try{
    		leituraDeveFalhar(pedido);
    		salvos.add(pedido);
    	} catch( PersistenciaException pe){
    		throw pe; //if caught, throws this doubles and passes to the next freak.
    	}
    		
    }
}
