// Mantém uma conexão aberta com o servidor; quando todas as páginas são fechadas, o servidor se encerra
new EventSource('/eventos');
