/*
 * Copyright (c) 2026. Arquitectura de Sistemas, DISC, UCN, Antofagasta.
 */

package cl.ucn.disc.arqsist.library.dao;

import cl.ucn.disc.arqsist.library.model.Book;
import com.j256.ormlite.support.ConnectionSource;

import java.sql.SQLException;
import java.util.List;

/**
 * Data Access Object (DAO) for managing Book entities.
 * Inherits standard CRUD and transaction operations.
 */
public final class BookDao extends BaseDao<Book> {

    /**
     * Constructs a new instance with the specified connection source.
     *
     * @param connectionSource The database connection source used for operations.
     */
    public BookDao(ConnectionSource connectionSource) {
        super(connectionSource, Book.class);
    }

    /**
     * Retrieves a 1-based page of books ordered by ID ascending.
     *
     * @param page The 1-based page number.
     * @param size The maximum number of items per page.
     * @return The list of books for the requested page.
     */
    public List<Book> listPage(int page, int size) {
        try {
            long offset = (long) (page - 1) * size;
            return this.dao.queryBuilder()
                    .orderBy("id", true)
                    .offset(offset)
                    .limit((long) size)
                    .query();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to query paginated books", e);
        }
    }

    /**
     * Counts the total number of books in the database.
     *
     * @return Total book count.
     */
    public long count() {
        try {
            return this.dao.countOf();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to count books", e);
        }
    }
}