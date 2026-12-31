package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.modules.FieldKind.CHOICE
import dev.cairn.agent.domains.modules.FieldKind.DATE
import dev.cairn.agent.domains.modules.FieldKind.LONG
import dev.cairn.agent.domains.modules.FieldKind.STARS
import java.time.LocalDate

private const val WANTED = "À lire"
private const val READING = "En cours"
private const val READ = "Lu"
private val GENRES = listOf("Roman", "Policier", "Science-fiction", "Fantasy", "Classique", "Essai", "BD", "Jeunesse", "Autre")
private val BOOK = CardType(
    "biblio.livre", "Livre", "Livres", listOf(
        Field("auteur", "Auteur"), Field("etat", "État", CHOICE, listOf(WANTED, READING, READ)), Field("note", "Note", STARS), Field("genre", "Genre", CHOICE, GENRES),
        Field("lecteur", "Lu par"), Field("fini", "Fini le", DATE), Field("prete", "Prêté à"), Field("citation", "Citations", LONG),
    ), titleLabel = "Titre", due = "À rendre le", remindDays = 3, photo = true, unique = true,
)
internal class KnownBook(val title: String, val author: String, val genre: String)

/** Bibliothèque : ce qu'on a lu, ce qu'on a prêté, et des idées tirées des livres aimés. Les autres livres d'un auteur se cherchent en ligne, d'un tap. */
internal object LibraryModule : Module(MiniApp.LIBRARY, listOf(BOOK), "J'ai fini le dernier Fred Vargas, 4 sur 5") {
    private val FINISHED = rx("^(?:j'ai|on a|(\\p{L}+) a) (?:fini|terminé|lu|dévoré) (?:de lire )?(.+)$")
    private val STARTED = rx("^(?:j'ai commencé|je commence|je lis|je suis en train de lire) (?:à lire |le livre )?(.+)$")
    private val TO_READ = rx("^(?:livres? à lire|à lire|je veux lire|j'aimerais lire|on m'a conseillé(?: le livre| de lire)?) ?:? ?(.+)$|^lire (.+? de \\p{Lu}.+)$")
    private val LENT = rx("^(?:j'ai|on a) prêté (?:le livre |mon livre |mon |ma )?(.+?) à (\\p{L}+)$")
    private val RETURN = rx("^(?:rendre|rapporter) (?:le livre |les livres |le |la |l')?(.+?)(?: à la (?:bibliothèque|médiathèque))$|^(?:livre )?emprunté ?:? (.+)$")
    private val LATEST = rx("^(?:le |un |l')?(?:dernier|nouveau|premier)(?: roman| livre)?(?: de| d')? ?(\\p{Lu}[\\p{L}'-]+(?: \\p{Lu}[\\p{L}'-]+)+)$")
    private val BY = Regex("^(.+?),? (?:de |d'|par )(\\p{Lu}[\\p{L}.'-]+(?: (?:de |du |d')?\\p{Lu}?[\\p{L}.'-]+)*)$")
    private val BOOKISH = word("livres?|romans?|bd|tome|bouquins?|polars?|manga")
    private val NOT_BOOKS = word("travail|rapport|courrier|mail|mails|message|dossier|courses|ménage|devoirs|repas|pain|lait|sport|séance|réunion|vaisselle|article|film|série|épisode|saison")

    val known: List<KnownBook> by lazy {
        javaClass.getResource("/modules/livres.txt")!!.readText().lines().filter { it.count { c -> c == '|' } == 2 && !it.startsWith("#") }
            .map { line -> line.split('|').map { it.trim() }.let { KnownBook(it[0], it[1], it[2]) } }
    }

    private fun book(text: String): Card? {
        val (stars, name) = rating(text) ?: (null to text.trim())
        val clean = name.trim(' ', ',', '.', '!').removePrefix("le livre ").removePrefix("livre ")
        val latest = LATEST.groups(clean)?.get(0)
        val by = BY.groups(clean)
        val title = latest?.let { "Le dernier $it" } ?: by?.get(0) ?: clean
        val listed = known.find { sameName(it.title, title) }
        if (title.isBlank()) return null
        return Card(BOOK.id, title(title)).with("auteur" to (latest ?: by?.get(1) ?: listed?.author), "genre" to listed?.genre, "note" to stars)
    }
    /** Un mot du livre, un auteur, une note ou un titre connu : sinon « j'ai fini le rapport » deviendrait un livre. */
    private fun sure(card: Card, said: String, view: ModuleView) = !NOT_BOOKS.containsMatchIn(said) &&
        (BOOKISH.containsMatchIn(said) || card["auteur"].isNotEmpty() || card["note"].isNotEmpty() || view.of(BOOK).any { sameName(it.title, card.title) } || known.any { sameName(it.title, card.title) } || rx("(?<!\\p{L})lu |lire ").containsMatchIn(said))

    override fun read(said: Said): Card? {
        val text = said.clause.trimEnd('.', '!')
        LENT.groups(text)?.let { (what, who) -> return book(what)?.takeIf { sure(it, text, said.view) }?.with("prete" to who) }
        if (said.date != null) RETURN.groups(said.rest)?.let { groups -> return book(groups.first { it.isNotEmpty() })?.copy(due = said.date) }
        TO_READ.groups(text)?.takeUnless { NOT_BOOKS.containsMatchIn(text) }?.let { groups -> return book(groups.first { it.isNotEmpty() })?.with("etat" to WANTED) }
        if (said.asked) return null
        STARTED.groups(text)?.let { return book(it[0])?.takeIf { card -> !NOT_BOOKS.containsMatchIn(text) && (card["auteur"].isNotEmpty() || BOOKISH.containsMatchIn(text) || said.view.of(BOOK).any { b -> sameName(b.title, card.title) }) }?.with("etat" to READING) }
        FINISHED.groups(text)?.let { (who, what) ->
            return book(what)?.takeIf { sure(it, text, said.view) }?.with("etat" to READ, "fini" to said.today, "lecteur" to who)
        }
        return null
    }

    /** Du même auteur ou du même genre que les livres notés 4 ou 5. */
    internal fun ideas(view: ModuleView): List<Pair<String, String>> {
        val books = view.of(BOOK)
        val liked = books.filter { (it.number("note") ?: 0.0) >= 4 }
        val authors = liked.map { it["auteur"] }.filter { it.isNotEmpty() }
        val genres = liked.map { it["genre"].ifEmpty { known.find { b -> sameName(b.author, it["auteur"]) }?.genre.orEmpty() } }.filter { it.isNotEmpty() }
        val own = books.filter { it["etat"] == WANTED }.sortedByDescending { it["auteur"] in authors || it["genre"] in genres }.map { it.title to listOf(it["auteur"], "dans ta liste").filter(String::isNotEmpty).joinToString(", ") }
        fun new(match: (KnownBook) -> Boolean) = known.filter { match(it) && books.none { b -> sameName(b.title, it.title) } }
        val same = new { it.author in authors }.map { it.title to "${it.author}, que tu as aimé" }
        val close = new { it.author !in authors && it.genre in genres }.sortedByDescending { b -> genres.count { it == b.genre } }.map { it.title to "${it.author}, ${it.genre.lowercase()}" }
        return (own.take(2) + same + own.drop(2) + close).distinctBy { it.first }
    }

    override fun highlights(view: ModuleView): List<Highlight> {
        val books = view.of(BOOK)
        val now = books.filter { it["etat"] == READING }
        val lent = books.filter { it["prete"].isNotEmpty() }
        val year = books.count { it["etat"] == READ && it.date("fini")?.year == view.today.year }
        val all = ideas(view)
        return listOfNotNull(
            Highlight("En ce moment", now.map { listOf(it.title, it["auteur"]).filter(String::isNotEmpty).joinToString(", ") }, listOfNotNull(now.singleOrNull()?.let { HighlightAction("Fini", Does.Save(it.with("etat" to READ, "fini" to view.today))) })).takeIf { now.isNotEmpty() },
            all.takeIf { it.isNotEmpty() }?.let { it[view.turn.mod(it.size)] }?.let { (title, why) -> Highlight("Et pourquoi pas « $title » ?", listOf(why.replaceFirstChar { it.uppercase() }), listOf(
                HighlightAction("Je le garde", Does.Save(book(title)!!.with("etat" to WANTED)), false), HighlightAction("Une autre idée", Does.Next),
            ).filter { action -> action.does != Does.Next || all.size > 1 }.filter { action -> action.does == Does.Next || books.none { sameName(it.title, title) } }) },
            online(view),
            *view.found(MiniApp.LIBRARY).toTypedArray(),
            Highlight("Prêtés", lent.map { "${it.title}, à ${it["prete"]}" }).takeIf { lent.isNotEmpty() },
            Highlight("Cette année", listOf("$year livre${if (year > 1) "s" else ""} lu${if (year > 1) "s" else ""}")).takeIf { year > 0 },
        )
    }

    /** Les auteurs notés 4 ou 5 d'abord, puis les derniers ajoutés. */
    private fun online(view: ModuleView): Highlight? {
        val authors = view.of(BOOK).filter { it["auteur"].isNotEmpty() }.sortedWith(compareByDescending<Card> { (it.number("note") ?: 0.0) >= 4 }.thenByDescending { it.id }).map { it["auteur"] }.distinct().take(3)
        if (authors.isEmpty()) return null
        return Highlight("Du même auteur", listOf("Cherche dans OpenLibrary.org. Seul le nom de l'auteur part."), authors.map { HighlightAction(it, Does.Search(booksAsk(it))) })
    }

    override fun answer(question: String, view: ModuleView): String? = when {
        Regex("prete").containsMatchIn(question) -> view.of(BOOK).filter { it["prete"].isNotEmpty() && (mentions(question, it.title) || mentions(question, it["prete"]) || "qui" !in question) }.joinToString("\n") { "${it.title} : prêté à ${it["prete"]}" }.ifEmpty { null }
        Regex("(?:quoi|que|quel livre).*lire|lire quoi|livre .*(?:conseille|propose)").containsMatchIn(question) ->
            ideas(view).take(3).joinToString("\n") { "• ${it.first} (${it.second})" }.ifEmpty { "Note d'abord un ou deux livres que tu as aimés, et je te proposerai la suite." }
        else -> null
    }

    override fun readPhoto(card: Card, lines: List<String>, today: LocalDate): Card {
        val text = lines.filter { it.count(Char::isLetter) > 3 }
        val found = known.find { b -> text.any { sameName(it, b.title) } }
        return card.copy(title = card.title.ifBlank { found?.title ?: printedTitle(text).orEmpty() }).let { it.with("auteur" to it["auteur"].ifEmpty { found?.author }, "genre" to it["genre"].ifEmpty { found?.genre }) }
    }
}
