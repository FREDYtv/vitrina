#!/bin/sh
# Создаёт ваш собственный ключ подписи. Запускайте на своём компьютере (нужен JDK: команда keytool).
set -e
OUT="${1:-vitrina-release.jks}"
if [ -e "$OUT" ]; then echo "Файл $OUT уже существует — выберите другое имя"; exit 1; fi
keytool -genkeypair -v -keystore "$OUT" -alias vitrina -keyalg RSA -keysize 4096 -validity 36500
echo
echo "Отпечатки ключа (опубликуйте их в описании релиза, чтобы пользователи могли сверить подпись APK):"
keytool -list -v -keystore "$OUT" -alias vitrina | grep -E "SHA1|SHA256"
echo
echo "Сохраните $OUT и пароль минимум в двух надёжных местах. Потеряете — обновлять приложение у пользователей будет нельзя."
echo "Никогда не публикуйте файл ключа и пароль (не кладите в репозиторий)."
