# multi_signal_monitor_fx.py
# SIGNALFX - Monitora TODOS os ativos com posições abertas no MT5
# Envia sinais OPEN e CLOSE para o app SignalFX via Firebase

import MetaTrader5 as mt5
import firebase_admin
from firebase_admin import credentials, messaging
import json
import time
from datetime import datetime, timezone

# ========================= CONFIGURAÇÕES =========================
# NÃO PRECISA MAIS LISTAR SÍMBOLOS! Ele pega TODOS os ativos com posições abertas
FIREBASE_KEY_PATH = "signalfx-2aba8-firebase-adminsdk-fbsvc-de55ad739a.json"  # SEU ARQUIVO
TOPIC = "signals"

# ======================= INICIALIZAÇÃO =========================
if not firebase_admin._apps:
    try:
        cred = credentials.Certificate(FIREBASE_KEY_PATH)
        firebase_admin.initialize_app(cred)
        print("Firebase inicializado com sucesso.")
    except Exception as e:
        print(f"ERRO AO INICIALIZAR FIREBASE: {e}")
        exit()

if not mt5.initialize():
    print(f"ERRO AO CONECTAR AO MT5: {mt5.last_error()}")
    exit()

print("Conectado ao MT5 | Monitorando TODOS os ativos com posições abertas")

# Rastreamento de posições
tracked_positions = {}

# ===================== FUNÇÕES PRINCIPAIS ======================
def get_open_positions():
    """Busca TODAS as posições abertas (qualquer ativo)"""
    all_positions = {}
    positions = mt5.positions_get()
    if positions:
        for pos in positions:
            all_positions[pos.ticket] = pos
    return all_positions

def send_firebase(data, msg_type):
    """Envia sinal pro app SignalFX"""
    message = messaging.Message(
        data={
            'type': msg_type,
            'payload': json.dumps(data, ensure_ascii=False)
        },
        topic=TOPIC
    )
    try:
        response = messaging.send(message)
        asset = data.get('asset', 'N/A')
        print(f"FCM | {asset} | {msg_type.upper()} | ID: {response}")
    except Exception as e:
        print(f"ERRO FCM: {e}")

def on_position_open(pos):
    symbol = pos.symbol
    action = 'BUY' if pos.type == mt5.ORDER_TYPE_BUY else 'SELL'
    signal_id = f"{symbol}_{action}_{int(pos.ticket)}"

    # Formatação automática por tipo de ativo
    symbol_info = mt5.symbol_info(symbol)
    digits = symbol_info.digits if symbol_info else 5
    
    # Forçar 2 casas para Ativos Específicos (BTC, XAU, Índices)
    if any(asset in symbol.upper() for asset in ["BTC", "ETH", "XAU", "GOLD", "US30", "NAS100", "GER40"]):
        digits = 2

    price_format = f"{{:.{digits}f}}"

    signal_payload = {
        'signal_id': signal_id,
        'asset': symbol,
        'action': action,
        'entry_price': price_format.format(pos.price_open),
        'take_profit': price_format.format(pos.tp) if pos.tp > 0 else "N/A",
        'stop_loss': price_format.format(pos.sl) if pos.sl > 0 else "N/A",
        'timestamp': datetime.now(timezone.utc).isoformat(),
        'status': 'OPEN'
    }
    send_firebase(signal_payload, 'signal_open')

    tracked_positions[pos.ticket] = {
        'symbol': symbol,
        'signal_id': signal_id,
        'volume': pos.volume
    }
    print(f"NOVO SINAL | {symbol} {action} @ {signal_payload['entry_price']} | Ticket: {pos.ticket}")

def on_position_close(ticket, profit):
    if ticket not in tracked_positions:
        return

    data = tracked_positions[ticket]
    symbol = data['symbol']
    pips = calculate_pips(symbol, profit, data['volume'])

    result_payload = {
        'signal_id': data['signal_id'],
        'asset': symbol,
        'result': 'GAIN' if profit >= 0 else 'LOSS',
        'profit_pips': f"{abs(pips):.1f}",
        'profit_usd': f"{profit:.2f}",
        'timestamp': datetime.now(timezone.utc).isoformat()
    }
    send_firebase(result_payload, 'signal_close')
    print(f"SINAL FECHADO | {symbol} | {result_payload['result']} | {abs(pips):.1f} pips | ${profit:.2f}")

    del tracked_positions[ticket]

def calculate_pips(symbol, profit, volume):
    if volume == 0: return 0

    # BTCUSD ou outros com 2 casas
    if "BTC" in symbol or "ETH" in symbol:
        return profit / volume

    symbol_info = mt5.symbol_info(symbol)
    if not symbol_info or symbol_info.trade_tick_value <= 0:
        return 0

    return profit / (volume * symbol_info.trade_tick_value)

# ======================== LOOP PRINCIPAL =========================
def monitor_loop():
    while True:
        try:
            current = get_open_positions()

            # Novas posições
            for ticket, pos in current.items():
                if ticket not in tracked_positions:
                    on_position_open(pos)

            # Posições fechadas
            closed = [t for t in tracked_positions if t not in current]
            for ticket in closed:
                deals = mt5.history_deals_get(position=ticket)
                if deals:
                    profit = sum(d.profit for d in deals if d.entry == mt5.DEAL_ENTRY_OUT)
                    on_position_close(ticket, profit)
                else:
                    print(f"AVISO | Ticket {ticket} fechado sem histórico.")
                    if ticket in tracked_positions:
                        del tracked_positions[ticket]

            active = len(tracked_positions)
            status = f"Posições ativas: {active}" if active > 0 else "Aguardando sinais..."
            print(f"{status}                              ", end='\r')

            time.sleep(2)

        except Exception as e:
            print(f"\nERRO: {e}")
            time.sleep(10)

# ======================= EXECUÇÃO =========================
if __name__ == "__main__":
    try:
        monitor_loop()
    except KeyboardInterrupt:
        print("\nDesligando...")
    finally:
        mt5.shutdown()
        print("MT5 desconectado.")
