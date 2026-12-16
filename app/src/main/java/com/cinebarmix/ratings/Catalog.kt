package com.cinebarmix.ratings

private const val ART = "file:///android_asset/catalog/"

internal val catalog: List<Title> = listOf(
    Title("Q282456", "Большой Бак", "Big Buck Bunny", 2008, Kind.MOVIE,
        mapOf(Source.IMDB to "tt1254207", Source.KINOPOISK to "420145", Source.TMDB to "10378"),
        posterUrl = ART + "500px-Big_buck_bunny_poster_big.jpg",
        description = "Лесные хулиганы обижают бабочек. Обычно миролюбивый кролик Бак решает проучить обидчиков.",
        backdropUrl = ART + "Big.Buck.Bunny.-.Frank.Bunny.png",
        credit = SUNFLOWER_CREDIT),
    Title("Q1173161", "Слёзы стали", "Tears of Steel", 2012, Kind.MOVIE,
        mapOf(Source.IMDB to "tt2285752", Source.KINOPOISK to "694072", Source.TMDB to "133701"),
        posterUrl = ART + "500px-Tos-poster.png",
        description = "В Амстердаме будущего учёные и военные пытаются воссоздать разговор двух влюблённых, " +
            "чтобы остановить войну с роботами.",
        backdropUrl = ART + "Blendertof3.jpg",
        credit = MANGO_CREDIT + " · Иллюстрация Michael Williamson"),
    Title("Q825197", "Мечта слонов", "Elephants Dream", 2006, Kind.MOVIE,
        mapOf(Source.IMDB to "tt0807840", Source.KINOPOISK to "313444", Source.TMDB to "9761"),
        posterUrl = ART + "500px-ElephantsDreamPoster.jpg",
        description = "Пруг ведёт Эмо по лабиринтам гигантской машины. Чем больше он рассказывает о её устройстве, " +
            "тем сильнее спутник сомневается в его словах.",
        backdropUrl = ART + "Elephants_Dream_s7_both.jpg",
        credit = ORANGE_CREDIT + " · Кадр Ton Roosendaal и команда · " +
            "Постер Bassam Kurdali, Andy Goralczyk, Blender Foundation · " +
            "CC BY 4.0 https://creativecommons.org/licenses/by/4.0/"),
    Title("Q925587", "Синтел", "Sintel", 2010, Kind.MOVIE,
        mapOf(Source.IMDB to "tt1727587", Source.KINOPOISK to "566766", Source.TMDB to "45745"),
        posterUrl = ART + "Sintel_poster.jpg",
        description = "Синтел спасает маленького дракона. Когда его уносит взрослый сородич, " +
            "девушка отправляется на поиски друга через горы и снежные пустоши.",
        backdropUrl = ART + "Sintel_1920x1080.webp",
        credit = DURIAN_CREDIT),
    Title("Q3500392", "Приключения Электроника", "The Adventures of the Elektronic", 1979, Kind.SERIES,
        mapOf(Source.IMDB to "tt0078673", Source.KINOPOISK to "77284", Source.TMDB to "65518"),
        description = "Школьник Серёжа Сыроежкин встречает робота, похожего на него как две капли воды, и " +
            "предлагает ему ходить в школу вместо себя."),
    Title("Q172241", "Побег из Шоушенка", "The Shawshank Redemption", 1994, Kind.MOVIE,
        mapOf(Source.IMDB to "tt0111161"),
        description = "Банкир Энди Дюфрейн попадает в тюрьму Шоушенк. Дружба с Рэдом помогает ему сохранить " +
            "надежду на свободу."),
    Title("Q25188", "Начало", "Inception", 2010, Kind.MOVIE, mapOf(Source.IMDB to "tt1375666"),
        description = "Кобб умеет добывать секреты из чужих снов. На этот раз ему предстоит внушить " +
            "человеку идею, которую тот сочтёт собственной."),
    Title("Q163872", "Тёмный рыцарь", "The Dark Knight", 2008, Kind.MOVIE,
        mapOf(Source.IMDB to "tt0468569"),
        description = "Бэтмен, прокурор Харви Дент и лейтенант Гордон пытаются положить конец власти мафии " +
            "в Готэме. В их планы вмешивается Джокер."),
    Title("Q777739", "Иван Васильевич меняет профессию", null, 1973, Kind.MOVIE,
        mapOf(Source.IMDB to "tt0070233", Source.KINOPOISK to "42664", Source.TMDB to "20803"),
        description = "Изобретатель Шурик открывает проход в XVI век. Управдом Бунша оказывается в царских " +
            "палатах, а Иван Грозный — в московской квартире."),
    Title("Q1999930", "Бриллиантовая рука", null, 1968, Kind.MOVIE,
        mapOf(Source.IMDB to "tt0062759", Source.KINOPOISK to "46225", Source.TMDB to "20873"),
        description = "Семён Горбунков возвращается из круиза с драгоценностями в гипсе. Теперь " +
            "контрабандисты придумывают, как вернуть свой товар.")
)
