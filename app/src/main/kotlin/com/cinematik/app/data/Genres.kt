package com.cinematik.app.data

/**
 * A genre as the app offers it. TMDB keeps separate genre lists for movies and series,
 * with different ids, different coverage and several series names left in English, so
 * each entry maps one Spanish name onto the id of each list (null where TMDB has none).
 */
data class GenreChoice(val name: String, val movieId: Int?, val tvId: Int?) {
    fun idFor(type: MediaType): Int? = if (type == MediaType.MOVIE) movieId else tvId
    val types: List<MediaType> get() = MediaType.entries.filter { idFor(it) != null }
}

/** Ids checked against TMDB's `genre/movie/list` and `genre/tv/list` on 2026-12-04. */
object GenreCatalog {
    private const val TV_ACTION_ADVENTURE = 10759
    private const val TV_SCIFI_FANTASY = 10765
    private const val TV_WAR_POLITICS = 10768

    val all: List<GenreChoice> = listOf(
        GenreChoice("Acción", 28, TV_ACTION_ADVENTURE),
        GenreChoice("Aventura", 12, TV_ACTION_ADVENTURE),
        GenreChoice("Animación", 16, 16),
        GenreChoice("Bélica", 10752, TV_WAR_POLITICS),
        GenreChoice("Ciencia ficción", 878, TV_SCIFI_FANTASY),
        GenreChoice("Comedia", 35, 35),
        GenreChoice("Crimen", 80, 80),
        GenreChoice("Documental", 99, 99),
        GenreChoice("Drama", 18, 18),
        GenreChoice("Familia", 10751, 10751),
        GenreChoice("Fantasía", 14, TV_SCIFI_FANTASY),
        GenreChoice("Historia", 36, null),
        GenreChoice("Infantil", null, 10762),
        GenreChoice("Misterio", 9648, 9648),
        GenreChoice("Música", 10402, null),
        GenreChoice("Reality", null, 10764),
        GenreChoice("Romance", 10749, null),
        GenreChoice("Suspenso", 53, null),
        GenreChoice("Terror", 27, null),
        GenreChoice("Western", 37, 37),
    )
}
