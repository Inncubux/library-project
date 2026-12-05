/*
 * Copyright (c) 2026. Arquitectura de Sistemas, DISC, UCN, Antofagasta.
 */

package cl.ucn.disc.arqsist.library.service;

import cl.ucn.disc.arqsist.library.dao.BookDao;
import cl.ucn.disc.arqsist.library.model.Book;
import cl.ucn.disc.arqsist.library.model.Page;

import java.util.List;

/**
 * Service class that manages operations and business logic for book.
 */
public final class BookService {

    public static final int DEFAULT_PAGE = 1;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    private final BookDao dao;

    /**
     * Constructs a new BookService.
     *
     * @param dao The DAO used for book persistence operations.
     */
    public BookService(BookDao dao) {
        this.dao = dao;
    }

    /**
     * Retrieves all books from the database.
     *
     * @return A list of all existing books.
     */
    public List<Book> findAll() {
        return dao.findAll();
    }

    /**
     * Retrieves a paginated slice of books.
     *
     * @param page 1-based page number (must be >= 1).
     * @param size Page size (must be between 1 and 100).
     * @return A {@link Page} containing the books and pagination metadata.
     * @throws IllegalArgumentException If page or size are out of valid bounds.
     */
    public Page<Book> listPage(int page, int size) {
        if (page < 1) {
            throw new IllegalArgumentException("Parameter 'page' must be >= 1");
        }
        if (size < 1 || size > MAX_SIZE) {
            throw new IllegalArgumentException("Parameter 'size' must be between 1 and " + MAX_SIZE);
        }
        long total = dao.count();
        List<Book> items = dao.listPage(page, size);
        return Page.of(items, page, size, total);
    }

    /**
     * Finds a book by its identifier.
     *
     * @param id The book ID.
     * @return The book if found.
     * @throws NotFoundException If no book exists with the given ID.
     */
    public Book findById(int id) throws NotFoundException {
        Book book = dao.findById(id);
        if (book == null) {
            throw new NotFoundException("Book not found: " + id);
        }
        return book;
    }

    /**
     * Registers a new book in the database, setting its initial available copies
     * to match the total copies.
     *
     * @param book The book entity to create.
     * @return The newly created book.
     */
    public Book create(Book book) {
        book.setAvailableCopies(book.getTotalCopies());
        dao.create(book);
        return book;
    }

    /**
     * Borrows a copy of a book by decrementing its available copy count.
     *
     * @param bookId The ID of the book to borrow.
     * @throws NotFoundException     If the book is not found.
     * @throws IllegalStateException If there are no available copies left to borrow.
     */
    public void borrow(int bookId) throws NotFoundException {
        Book book = dao.findById(bookId);
        if (book == null) {
            throw new NotFoundException("Book not found: " + bookId);
        }
        if (book.getAvailableCopies() <= 0) {
            throw new IllegalStateException("No available copies of book " + bookId);
        }

        book.setAvailableCopies(book.getAvailableCopies() - 1);
        dao.update(book);
    }

    /**
     * Returns a copy of a book by incrementing its available copy count.
     *
     * @param bookId The ID of the book to return.
     * @throws NotFoundException If the book is not found.
     */
    public void returnCopy(int bookId) throws NotFoundException {
        Book book = dao.findById(bookId);
        if (book == null) {
            throw new NotFoundException("Book not found: " + bookId);
        }

        book.setAvailableCopies(book.getAvailableCopies() + 1);
        dao.update(book);
    }
}