# SECRET CHAT — Android

Полноценный Android-проект на Kotlin + Jetpack Compose с Firebase Authentication и Cloud Firestore.

## Уже реализовано
- Регистрация и вход по email/паролю.
- Создание профиля пользователя.
- Поиск пользователей по username.
- Создание личного диалога.
- Онлайн-обновление списка чатов и сообщений через Firestore listeners.
- Отправка текстовых сообщений.
- Неоновый тёмный интерфейс.

## Важно: подключение Firebase обязательно
ZIP можно собрать в APK сразу, но для реальной регистрации и обмена сообщениями нужно подключить собственный Firebase-проект. Firebase-проект и его ключи нельзя создать за тебя без доступа к твоему аккаунту.

### 1. Создай Firebase-проект
1. Открой https://console.firebase.google.com/
2. Создай проект `SECRET CHAT`.
3. Добавь Android-приложение с package name: `com.secretchat.app`.
4. Скопируй значения из Firebase Android app setup:
   - API key
   - App ID
   - Project ID
   - Project number (это Sender ID)

### 2. Включи вход по email
Firebase Console → Authentication → Get started → Sign-in method → Email/Password → Enable.

### 3. Создай Firestore
Firebase Console → Firestore Database → Create database.

Для первой проверки можно выбрать тестовый режим, но перед публичным использованием обязательно установи правила безопасности ниже.

### 4. Добавь Firebase параметры в GitHub Actions
В репозитории открой Settings → Secrets and variables → Actions → New repository secret.
Создай четыре secrets с точными именами:
- `FIREBASE_API_KEY`
- `FIREBASE_APP_ID`
- `FIREBASE_PROJECT_ID`
- `FIREBASE_SENDER_ID`

Вставь соответствующие значения из Firebase Console. Workflow передаст их Gradle при сборке.

Если собираешь локально, передай их как Gradle project properties, например:
`./gradlew assembleDebug -PFIREBASE_API_KEY=... -PFIREBASE_APP_ID=... -PFIREBASE_PROJECT_ID=... -PFIREBASE_SENDER_ID=...`

### 5. Firestore rules
В Firebase Console → Firestore Database → Rules вставь:

```text
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    function signedIn() {
      return request.auth != null;
    }
    match /users/{userId} {
      allow create: if signedIn() && request.auth.uid == userId;
      allow read: if signedIn();
      allow update, delete: if signedIn() && request.auth.uid == userId;
    }
    match /chats/{chatId} {
      allow read, create: if signedIn() && request.auth.uid in request.resource.data.members;
      allow update: if signedIn() && request.auth.uid in resource.data.members;
      allow delete: if false;
      match /messages/{messageId} {
        allow read: if signedIn() &&
          request.auth.uid in get(/databases/$(database)/documents/chats/$(chatId)).data.members;
        allow create: if signedIn() &&
          request.auth.uid == request.resource.data.senderId &&
          request.auth.uid in get(/databases/$(database)/documents/chats/$(chatId)).data.members &&
          request.resource.data.text is string &&
          request.resource.data.text.size() > 0 &&
          request.resource.data.text.size() <= 5000;
        allow update, delete: if false;
      }
    }
  }
}
```

Примечание: это стартовые правила для прототипа. Перед широким запуском нужно усилить проверку создания чатов и профилей, добавить антиспам и тесты правил.

## Сборка APK через GitHub
1. Создай репозиторий на GitHub.
2. Загрузи в него содержимое ZIP (именно содержимое, не папку-обёртку).
3. Открой вкладку Actions.
4. Запусти workflow `Build Android APK`.
5. После успешной сборки открой запуск workflow и скачай artifact `secret-chat-apk`.
6. Распакуй artifact ZIP — внутри будет `app-debug.apk`.

## Ограничения первой версии
- Голосовые/видеозвонки, загрузка фото/файлов, push-уведомления и сквозное шифрование пока не реализованы.
- Текущая версия передаёт сообщения через Firebase по TLS, но это не сквозное шифрование. Не используй её для особо чувствительных переписок.
- Для production-релиза потребуются более строгие Firestore Rules, проверка уникальности username, блокировки/жалобы, восстановление пароля и тестирование.
