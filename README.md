# EQAlertTV - Android TV Deprem Uyarı (TATBİKAT)

Tetikleme **token + drill=true** gerektirir.

## TV / PC IP'leri
- TV: 192.168.1.104
- PC: 192.168.1.108

## Curl örneği (PC'den çalıştır)
```bash
curl -X POST http://192.168.1.104:8765/alert \
  -H "Content-Type: application/json" \
  -d '{
    "token":"MY_SECRET_PIN_1234",
    "drill": true,
    "title":"DEPREM UYARISI",
    "body":"Marmara Denizi – İstanbul yakınlarında 6.2 büyüklüğünde deprem",
    "seconds":20,
    "delaySec":5,
    "siren":true
  }'
```

NOT: To enable siren, add an MP3 named siren.mp3 at app/src/main/res/raw/siren.mp3
