# 라이브러리(Room, Compose, Coil, ML Kit, kotlinx.serialization)는 저마다 자기 규칙을 갖고 온다.
-keepattributes SourceFile,LineNumberTable

# security-crypto 가 쓰는 Tink 의 컴파일 전용 주석.
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
