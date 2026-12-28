package com.markscene.app.domain

/** 사진 인식 라벨(영어) → 태그로 쓸 우리말. 여기 없는 라벨은 자동으로 붙이지 않는다. */
object Labels {
    private val KOREAN: Map<String, String> = """
        Food=음식|Cuisine=음식|Fast food=패스트푸드|Bread=빵|Cake=케이크|Coffee=커피|Cup=컵|Mug=컵|Fruit=과일
        Vegetable=채소|Pizza=피자|Sushi=초밥|Juice=주스|Wine=와인|Beer=맥주|Tableware=그릇|Lunch=점심|Supper=저녁
        Dog=개|Cat=고양이|Bird=새|Horse=말|Pet=반려동물|Butterfly=나비|Insect=곤충|Duck=오리|Bear=곰
        Flower=꽃|Plant=식물|Tree=나무|Forest=숲|Garden=정원|Flowerpot=화분|Petal=꽃|Grass=풀|Leaf=잎
        Sky=하늘|Cloud=구름|Sunset=노을|Rainbow=무지개|Snow=눈|Rain=비|Ice=얼음|Lightning=번개|Moon=달
        Beach=바닷가|Sea=바다|Ocean=바다|Lake=호수|River=강|Mountain=산|Waterfall=폭포|Sand=모래|Island=섬
        Building=건물|Skyscraper=고층 건물|Bridge=다리|Tower=탑|Castle=성|Church=교회|Temple=절|Stairs=계단|Window=창
        City=도시|Skyline=도시|Road=길|Street=거리|Park=공원|Playground=놀이터|Farm=농장|Pier=부두|Stadium=경기장
        Car=자동차|Bus=버스|Train=기차|Bicycle=자전거|Motorcycle=오토바이|Airplane=비행기|Aircraft=비행기|Boat=배|Ship=배
        Desk=책상|Chair=의자|Couch=소파|Bed=침대|Room=방|Kitchen=부엌|Bathroom=욕실|Shelf=선반|Lamp=조명
        Computer=컴퓨터|Laptop=노트북|Mobile phone=휴대폰|Camera=카메라|Clock=시계|Watch=손목시계|Piano=피아노|Guitar=기타
        Book=책|Paper=종이|Receipt=영수증|Newspaper=신문|Poster=포스터|Handwriting=손글씨|Drawing=그림|Painting=그림|Toy=장난감
        Bag=가방|Handbag=가방|Shoe=신발|Sneakers=운동화|Hat=모자|Glasses=안경|Jacket=겉옷|Dress=원피스|Umbrella=우산
        Running=달리기|Swimming=수영|Soccer=축구|Baseball=야구|Basketball=농구|Skiing=스키|Dance=춤|Fishing=낚시|Camping=캠핑
        Concert=공연|Party=파티|Christmas=크리스마스|Fireworks=불꽃놀이|Wedding=결혼식|Museum=박물관|Aquarium=수족관|Bonfire=모닥불|Candle=초
    """.trimIndent()
        .split('|', '\n')
        .associate { it.substringBefore('=').trim().lowercase() to it.substringAfter('=').trim() }

    fun korean(label: String): String? = KOREAN[label.trim().lowercase()]
}
