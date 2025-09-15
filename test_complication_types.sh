#!/bin/bash

echo "=== Teste Direto das Complications ==="
echo "Testando tipos suportados pelo nosso app..."

echo -e "\n1. Verificando serviços registrados:"
adb shell dumpsys package com.seudominio.binancemargin | grep -A10 "service.*Enhanced"

echo -e "\n2. Testando invocação direta dos serviços:"
adb shell am broadcast -a "android.support.wearable.complications.ACTION_COMPLICATION_UPDATE_REQUEST" -n com.seudominio.binancemargin/.services.EnhancedMarginComplicationService

echo -e "\n3. Verificando logs em tempo real:"
timeout 10 adb logcat | grep -i "enhanced\|margin\|complication"

echo -e "\nTeste concluído!"