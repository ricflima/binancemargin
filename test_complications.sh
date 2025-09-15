#!/bin/bash

echo "=== Testando Complications ==="

echo "1. Verificando serviços registrados:"
adb shell dumpsys package com.seudominio.binancemargin | grep -A5 "service"

echo -e "\n2. Verificando metadados:"
adb shell dumpsys package com.seudominio.binancemargin | grep -A2 -B2 "SUPPORTED_TYPES"

echo -e "\n3. Testando logs em tempo real:"
echo "Inicie o teste de complication no emulador agora..."
echo "Monitorando logs por 30 segundos..."

timeout 30 adb logcat | grep -i "enhanced\|margin\|complication"

echo -e "\nTeste concluído!"