# send_message_fx.py
import json
import firebase_admin
from firebase_admin import credentials, messaging
from datetime import datetime, timezone

# ========================= CONFIGURAÇÕES =========================
FIREBASE_KEY_PATH = "signalfx-2aba8-firebase-adminsdk-fbsvc-de55ad739a.json"  # SEU ARQUIVO
TOPIC = "signals"
# VVVV  EDITE A LINHA ABAIXO PARA MUDAR A MENSAGEM  VVVV
MESSAGE_TO_SEND = "The signals sent are in the GMT-3 time zone but work in real-time live."
# ^^^^  EDITE A LINHA ACIMA PARA MUDAR A MENSAGEM  ^^^^ 

# ======================= INICIALIZAÇÃO =========================
def initialize_firebase():
    if not firebase_admin._apps:
        try:
            cred = credentials.Certificate(FIREBASE_KEY_PATH)
            firebase_admin.initialize_app(cred)
            print("Firebase inicializado com sucesso.")
            return True
        except Exception as e:
            print(f"ERRO AO INICIALIZAR FIREBASE: {e}")
            return False
    return True

# ===================== FUNÇÃO DE ENVIO ======================
def send_custom_message(message_text):
    """Envia uma mensagem de texto para o app SignalFX"""

    message_payload = {
        'message': message_text,
        'timestamp': datetime.now(timezone.utc).isoformat() # Envia em UTC no formato ISO
    }

    message = messaging.Message(
        data={
            'type': 'custom_message',
            'payload': json.dumps(message_payload, ensure_ascii=False)
        },
        topic=TOPIC
    )
    try:
        response = messaging.send(message)
        print(f"TEST '{TOPIC}' | ID: {response}")
    except Exception as e:
        print(f"ERRO AO ENVIAR MENSAGEM FCM: {e}")

# ======================== EXECUÇÃO =========================
if __name__ == "__main__":
    if initialize_firebase():
        send_custom_message(MESSAGE_TO_SEND)
