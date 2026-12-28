package com.bidflow.notification.websocket;

/**
 * Uma mensagem a caminho das réplicas.
 *
 * @param userId só esta pessoa recebe, ou null quando a mensagem é de todos que assinaram o destino
 */
record LiveMessage(String userId, String destination, Object payload) {
}
