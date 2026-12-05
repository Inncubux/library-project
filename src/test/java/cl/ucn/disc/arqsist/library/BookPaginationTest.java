/*
 * Copyright (c) 2026. Arquitectura de Sistemas, DISC, UCN, Antofagasta.
 */

package cl.ucn.disc.arqsist.library;

import cl.ucn.disc.arqsist.library.controller.BookController;
import cl.ucn.disc.arqsist.library.dao.BookDao;
import cl.ucn.disc.arqsist.library.db.Database;
import cl.ucn.disc.arqsist.library.model.Book;
import cl.ucn.disc.arqsist.library.model.Page;
import cl.ucn.disc.arqsist.library.service.BookService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.javalin.Javalin;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests pagination behavior on BookService and GET /books.
 */
final class BookPaginationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void paginationDefaultBoundsAndValidation() throws Exception {
        Database db = new Database("jdbc:sqlite::memory:");
        BookService bookService = new BookService(new BookDao(db.connectionSource()));

        for (int i = 1; i <= 55; i++) {
            bookService.create(new Book("Book " + i, "Author " + i, "ISBN-" + i, 3));
        }

        // 1. Validación directa en capa de servicio
        Page<Book> p1 = bookService.listPage(1, 20);
        assertEquals(20, p1.items().size());
        assertEquals(55, p1.total());
        assertEquals(3, p1.totalPages());

        Page<Book> p3 = bookService.listPage(3, 20);
        assertEquals(15, p3.items().size());
        assertEquals("Book 41", p3.items().get(0).getTitle());

        assertThrows(IllegalArgumentException.class, () -> bookService.listPage(0, 20));
        assertThrows(IllegalArgumentException.class, () -> bookService.listPage(1, 500));

        // 2. Prueba HTTP real sobre Javalin en puerto libre (0)
        Javalin app = Javalin.create(config -> new BookController(bookService).register(config)).start(0);
        try {
            String baseUrl = "http://localhost:" + app.port();
            HttpClient client = HttpClient.newHttpClient();

            // Por defecto: page=1, size=20
            HttpResponse<String> resDefault = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/books")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, resDefault.statusCode());
            Page<Book> page1 = MAPPER.readValue(resDefault.body(), new TypeReference<>() {});
            assertEquals(20, page1.items().size());
            assertEquals(1, page1.page());
            assertEquals(20, page1.size());
            assertEquals(55, page1.total());
            assertEquals(3, page1.totalPages());
            assertEquals("Book 1", page1.items().get(0).getTitle());

            // Última página parcial: page=3, size=20 -> 15 registros
            HttpResponse<String> resLast = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/books?page=3&size=20")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, resLast.statusCode());
            Page<Book> page3 = MAPPER.readValue(resLast.body(), new TypeReference<>() {});
            assertEquals(15, page3.items().size());
            assertEquals("Book 41", page3.items().get(0).getTitle());

            // Parámetros fuera de rango o no numéricos -> HTTP 400
            for (String invalidQuery : new String[]{"?page=0", "?size=0", "?size=101", "?page=abc"}) {
                HttpResponse<String> badRes = client.send(
                        HttpRequest.newBuilder(URI.create(baseUrl + "/books" + invalidQuery)).GET().build(),
                        HttpResponse.BodyHandlers.ofString()
                );
                assertEquals(400, badRes.statusCode());
            }
        } finally {
            app.stop();
        }
    }
}