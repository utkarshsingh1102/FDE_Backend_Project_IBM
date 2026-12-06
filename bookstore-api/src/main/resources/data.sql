-- =====================================================================
-- Book Worm e-Bookstore — data.sql (seed data)
-- Portable (PostgreSQL 16 + H2 2.x MODE=PostgreSQL) and idempotent:
-- every INSERT is guarded by WHERE NOT EXISTS on a natural key (code, slug,
-- isbn, email, order_number) and never hard-codes surrogate ids, so identity
-- sequences stay correct and re-running on every start is safe.
-- Copy verbatim to bookstore-api/src/main/resources/data.sql (WP0).
--
-- Seed logins (BCrypt $2a$10):
--   admin@bookworm.in  / Admin@123   (ADMIN)
--   reader@bookworm.in / Reader@123  (CUSTOMER, wallet Rs 2000.00, 200 gift points)
-- =====================================================================

-- ---------- Stores, policies, catalogs ----------
INSERT INTO stores (code, name, description, active, is_default)
SELECT 'BW-ONLINE', 'Book Worm Online', 'Default online storefront for Book Worm', TRUE, TRUE
WHERE NOT EXISTS (SELECT 1 FROM stores WHERE code = 'BW-ONLINE');

INSERT INTO stores (code, name, description, active, is_default)
SELECT 'BW-CAMPUS', 'Book Worm Campus Pop-up', 'Seasonal campus book fair store', TRUE, FALSE
WHERE NOT EXISTS (SELECT 1 FROM stores WHERE code = 'BW-CAMPUS');

INSERT INTO store_policies (store_id)
SELECT s.id FROM stores s
WHERE s.code IN ('BW-ONLINE', 'BW-CAMPUS')
  AND NOT EXISTS (SELECT 1 FROM store_policies p WHERE p.store_id = s.id);

INSERT INTO catalogs (store_id, name, slug, description, visibility, active)
SELECT s.id, 'Main Catalogue', 'main-catalogue', 'All books available to every visitor', 'PUBLIC', TRUE
FROM stores s WHERE s.code = 'BW-ONLINE'
  AND NOT EXISTS (SELECT 1 FROM catalogs WHERE slug = 'main-catalogue');

INSERT INTO catalogs (store_id, name, slug, description, visibility, active)
SELECT s.id, 'Members Exclusives', 'members-exclusives', 'Collector and signed editions for registered members', 'MEMBERS_ONLY', TRUE
FROM stores s WHERE s.code = 'BW-ONLINE'
  AND NOT EXISTS (SELECT 1 FROM catalogs WHERE slug = 'members-exclusives');

-- ---------- Categories ----------
-- Parent (tag / breadcrumb) categories, not shown in the sidebar
INSERT INTO categories (name, slug, description, parent_id, show_in_menu, sort_order)
SELECT 'Fiction', 'fiction', 'Imaginative storytelling', NULL, FALSE, 100
WHERE NOT EXISTS (SELECT 1 FROM categories WHERE slug = 'fiction');

INSERT INTO categories (name, slug, description, parent_id, show_in_menu, sort_order)
SELECT 'Non-Fiction', 'non-fiction', 'Factual and practical books', NULL, FALSE, 101
WHERE NOT EXISTS (SELECT 1 FROM categories WHERE slug = 'non-fiction');

-- Sidebar categories (wireframe order) + tag-only children
INSERT INTO categories (name, slug, description, parent_id, show_in_menu, sort_order)
SELECT v.name, v.slug, v.description, p.id, v.show_in_menu, v.sort_order
FROM (VALUES
    ('Romance',                'romance',               'Love stories',                          'fiction',     TRUE,  1),
    ('Mystery',                'mystery',               'Whodunits and suspense',                'fiction',     TRUE,  2),
    ('Science Fiction',        'science-fiction',       'Futures, space and technology',         'fiction',     TRUE,  3),
    ('Fantasy',                'fantasy',               'Magic, myth and other worlds',          'fiction',     TRUE,  4),
    ('Historical',             'historical',            'Stories set in the past',               'fiction',     TRUE,  5),
    ('Biography',              'biography',             'Lives of remarkable people',            'non-fiction', TRUE,  6),
    ('Self-help',              'self-help',             'Personal growth and productivity',      'non-fiction', TRUE,  7),
    ('Memoir',                 'memoir',                'First-person life stories',             'non-fiction', TRUE,  8),
    ('Travel',                 'travel',                'Journeys and destinations',             'non-fiction', TRUE,  9),
    ('Cooking',                'cooking',               'Recipes and food culture',              'non-fiction', TRUE, 10),
    ('Children''s',            'childrens',             'Books for young readers',               'fiction',     TRUE, 11),
    ('Young Adult',            'young-adult',           'Stories for teens',                     'fiction',     TRUE, 12),
    ('Comics & Graphic Novels','comics-graphic-novels', 'Illustrated storytelling',              'fiction',     TRUE, 13),
    ('Poetry',                 'poetry',                'Verse and spoken word',                 'fiction',     TRUE, 14),
    ('Drama',                  'drama',                 'Plays and dramatic works',              'fiction',     TRUE, 15),
    ('Science',                'science',               'Popular science',                       'non-fiction', TRUE, 16),
    ('Philosophy',             'philosophy',            'Ideas about life and mind',             'non-fiction', TRUE, 17),
    ('Religion',               'religion',              'Faith and spirituality',                'non-fiction', TRUE, 18),
    ('Language Learning',      'language-learning',     'Learn a new language',                  'non-fiction', TRUE, 19),
    ('Thriller',               'thriller',              'Edge-of-the-seat suspense (tag)',       'fiction',     FALSE, 50),
    ('Horror',                 'horror',                'Chilling and eerie tales (tag)',        'fiction',     FALSE, 51)
) AS v(name, slug, description, parent_slug, show_in_menu, sort_order)
JOIN categories p ON p.slug = v.parent_slug
WHERE NOT EXISTS (SELECT 1 FROM categories c WHERE c.slug = v.slug);

-- ---------- Publishers ("brands") ----------
INSERT INTO publishers (name, slug, description, website, logo_url)
SELECT v.name, v.slug, v.description, v.website, v.logo_url
FROM (VALUES
    ('ABC Publishers',   'abc-publishers',   'Practical non-fiction and wellbeing titles.',      'https://abc-publishers.example.com',   'https://placehold.co/120x120?text=ABC'),
    ('Lotus Leaf Press', 'lotus-leaf-press', 'Independent press for learning and literature.',   'https://lotusleaf.example.com',        'https://placehold.co/120x120?text=Lotus'),
    ('Northstar Books',  'northstar-books',  'Big ideas, bold fiction and graphic novels.',      'https://northstar.example.com',        'https://placehold.co/120x120?text=Northstar'),
    ('Peacock Prints',   'peacock-prints',   'Mysteries, food writing and Indian-language fiction.', 'https://peacockprints.example.com', 'https://placehold.co/120x120?text=Peacock'),
    ('Banyan House',     'banyan-house',     'Romance, history, poetry and books for children.', 'https://banyanhouse.example.com',      'https://placehold.co/120x120?text=Banyan')
) AS v(name, slug, description, website, logo_url)
WHERE NOT EXISTS (SELECT 1 FROM publishers p WHERE p.slug = v.slug);

-- ---------- Authors ("My Writers") ----------
INSERT INTO authors (name, slug, bio, photo_url)
SELECT v.name, v.slug, v.bio, v.photo_url
FROM (VALUES
    ('Arjun Patel',    'arjun-patel',    'Productivity coach and author who helps professionals reclaim deep focus.', 'https://placehold.co/200x200?text=AP'),
    ('Raj Patel',      'raj-patel',      'Educator and learning scientist writing about lifelong learning.',          'https://placehold.co/200x200?text=RP'),
    ('James Wright',   'james-wright',   'Leadership mentor and keynote speaker on goal setting.',                     'https://placehold.co/200x200?text=JW'),
    ('James Adams',    'james-adams',    'Crime novelist known for atmospheric, haunting thrillers.',                  'https://placehold.co/200x200?text=JA'),
    ('Jessica Martin', 'jessica-martin', 'Romance writer whose stories celebrate second chances.',                     'https://placehold.co/200x200?text=JM'),
    ('Laura Mitchell', 'laura-mitchell', 'Former aerospace engineer turned science-fiction author.',                   'https://placehold.co/200x200?text=LM'),
    ('Daniel Reed',    'daniel-reed',    'Daniel Reed is a writer, minimalist and productivity coach. With a passion for intentional living, he has dedicated his career to helping individuals simplify their lives - one habit, one space and one thought at a time.', 'https://placehold.co/200x200?text=DR'),
    ('Clara Nelson',   'clara-nelson',   'Mystery author who loves old houses and older secrets.',                    'https://placehold.co/200x200?text=CN'),
    ('Emily Parker',   'emily-parker',   'Children''s and young-adult author of warm, brave adventures.',              'https://placehold.co/200x200?text=EP'),
    ('Meera Iyer',     'meera-iyer',     'Fantasy novelist inspired by South Indian folklore.',                        'https://placehold.co/200x200?text=MI'),
    ('Vikram Sethi',   'vikram-sethi',   'Historian and novelist of the princely states.',                             'https://placehold.co/200x200?text=VS'),
    ('Ananya Rao',     'ananya-rao',     'Home cook and food writer tracing India''s spice trails.',                   'https://placehold.co/200x200?text=AR'),
    ('Kabir Menon',    'kabir-menon',    'Travel writer and trekker based in Kerala.',                                 'https://placehold.co/200x200?text=KM'),
    ('Nandita Bose',   'nandita-bose',   'Memoirist and columnist.',                                                   'https://placehold.co/200x200?text=NB'),
    ('Arvind Rao',     'arvind-rao',     'Astrophysicist who writes popular science for curious minds.',               'https://placehold.co/200x200?text=AVR'),
    ('Ira Kapoor',     'ira-kapoor',     'Poet and playwright.',                                                       'https://placehold.co/200x200?text=IK'),
    ('Sunita Verma',   'sunita-verma',   'Language teacher with 20 years of classroom experience.',                    'https://placehold.co/200x200?text=SV'),
    ('Devika Nair',    'devika-nair',    'Hindi novelist of small-town love stories.',                                 'https://placehold.co/200x200?text=DN'),
    ('Rohan Das',      'rohan-das',      'Graphic novelist and illustrator.',                                          'https://placehold.co/200x200?text=RD'),
    ('Pranav Joshi',   'pranav-joshi',   'Writer on faith, prayer and contemplative practice.',                        'https://placehold.co/200x200?text=PJ'),
    ('Farah Qureshi',  'farah-qureshi',  'Business journalist and biographer.',                                        'https://placehold.co/200x200?text=FQ')
) AS v(name, slug, bio, photo_url)
WHERE NOT EXISTS (SELECT 1 FROM authors a WHERE a.slug = v.slug);

-- ---------- Books ----------
-- Seeded rating_average / rating_count / copies_sold represent imported history,
-- new reviews adjust them incrementally (see 02-data-model.md, BR-REV-2).
INSERT INTO books (catalog_id, isbn, title, slug, short_description, description, author_id, publisher_id,
                   primary_category_id, book_format, language, page_count, price, stock_quantity,
                   rating_average, rating_count, copies_sold, published_date, cover_front_url, cover_back_url,
                   delivery_days, active)
SELECT cat.id, v.isbn, v.title, v.slug, v.short_description, v.description, a.id, p.id, c.id,
       v.book_format, v.language, v.page_count, v.price, v.stock_quantity, v.rating_average, v.rating_count,
       v.copies_sold, v.published_date,
       'https://placehold.co/300x450?text=' || v.slug,
       'https://placehold.co/300x450?text=' || v.slug || '-back',
       v.delivery_days, TRUE
FROM (VALUES
    ('main-catalogue', '978-93-90001-01-1', 'The Art of Focus', 'the-art-of-focus', 'Practical guide to mastering focus & boosting productivity every day.', 'How to prioritise your life for maximum productivity: routines, deep-work blocks and distraction-proof habits.', 'arjun-patel', 'abc-publishers', 'self-help', 'PAPERBACK', 'English', 224, 399.00, 120, 4.60, 212, 640, DATE '2025-03-14', 3),
    ('main-catalogue', '978-93-90001-02-8', 'The Art of Learning', 'the-art-of-learning', 'Master the mindset and methods for effective lifelong learning.', 'Evidence-based techniques - spaced practice, retrieval and reflection - to learn anything faster.', 'raj-patel', 'lotus-leaf-press', 'self-help', 'PAPERBACK', 'English', 256, 259.00, 90, 4.40, 158, 455, DATE '2024-08-02', 3),
    ('main-catalogue', '978-93-90001-03-5', 'The Path to Success', 'the-path-to-success', 'A practical guide to achieving goals with clarity and confidence.', 'Set meaningful goals, build momentum and stay resilient with a simple weekly system.', 'james-wright', 'northstar-books', 'self-help', 'PAPERBACK', 'English', 208, 359.00, 75, 4.50, 176, 520, DATE '2025-01-20', 3),
    ('main-catalogue', '978-93-90001-04-2', 'The Midnight Hour', 'the-midnight-hour', 'Haunting tale of a man''s journey & the shadows of a forgotten past.', 'A night-shift watchman uncovers a decades-old disappearance in a fog-bound hill town.', 'james-adams', 'peacock-prints', 'mystery', 'PAPERBACK', 'English', 312, 299.00, 140, 4.30, 390, 980, DATE '2024-10-31', 4),
    ('main-catalogue', '978-93-90001-05-9', 'Beneath the Stars', 'beneath-the-stars', 'A heartwarming tale, where two souls discover who you need.', 'Two strangers on a desert star-gazing tour find more than constellations.', 'jessica-martin', 'banyan-house', 'romance', 'HARDCOVER', 'English', 288, 499.00, 60, 4.20, 301, 870, DATE '2025-02-14', 4),
    ('main-catalogue', '978-93-90001-06-6', 'The Final Frontier', 'the-final-frontier', 'A mission to space secrets to change humanity forever.', 'The crew of the Aryabhata-IX intercepts a signal that rewrites the history of the solar system.', 'laura-mitchell', 'northstar-books', 'science-fiction', 'PAPERBACK', 'English', 352, 359.00, 85, 4.10, 244, 760, DATE '2025-06-05', 4),
    ('main-catalogue', '978-93-90001-07-3', 'Joy of Minimalism', 'joy-of-minimalism', 'Declutter your life to uncover peace, clarity, and joy.', 'In The Joy of Minimalism, Daniel Reed guides you through practical strategies to declutter your mind, space and schedule.', 'daniel-reed', 'abc-publishers', 'self-help', 'PAPERBACK', 'English', 176, 149.00, 200, 4.80, 96, 145, DATE '2026-11-10', 2),
    ('main-catalogue', '978-93-90001-08-0', 'The Vanishing House', 'the-vanishing-house', 'A chilling mystery unfolds within a house that disappears.', 'Every full moon the house on Hill Road vanishes - and this time someone is inside.', 'clara-nelson', 'peacock-prints', 'mystery', 'EBOOK', 'English', 240, 99.00, 9999, 4.00, 41, 120, DATE '2026-10-28', 0),
    ('main-catalogue', '978-93-90001-09-7', 'The Lost Kitten', 'the-lost-kitten', 'A heartwarming tale of courage, friendship, and feline adventure.', 'Mishti the kitten braves the monsoon to find her way home.', 'emily-parker', 'banyan-house', 'childrens', 'HARDCOVER', 'English', 48, 339.00, 70, 4.70, 33, 88, DATE '2026-11-22', 3),
    ('main-catalogue', '978-93-90001-10-3', 'Dragons of Eldoria', 'dragons-of-eldoria', 'An apprentice cartographer maps a kingdom of sleeping dragons.', 'Epic fantasy steeped in folklore, rivalry and the price of power.', 'meera-iyer', 'lotus-leaf-press', 'fantasy', 'PAPERBACK', 'English', 420, 449.00, 65, 4.40, 120, 310, DATE '2025-09-12', 4),
    ('main-catalogue', '978-93-90001-11-0', 'The Last Maharaja''s Court', 'the-last-maharajas-court', 'Intrigue and romance in a fading princely state.', 'A court musician witnesses the final year of a kingdom before independence.', 'vikram-sethi', 'banyan-house', 'historical', 'HARDCOVER', 'English', 384, 599.00, 40, 4.30, 77, 190, DATE '2024-12-01', 5),
    ('main-catalogue', '978-93-90001-12-7', 'Spice Routes', 'spice-routes', 'A home cook''s journey through India''s spice trails, with 80 recipes.', 'Stories and recipes from Kerala pepper gardens to Kashmiri saffron fields.', 'ananya-rao', 'peacock-prints', 'cooking', 'PAPERBACK', 'English', 260, 549.00, 55, 4.60, 64, 230, DATE '2025-04-18', 3),
    ('main-catalogue', '978-93-90001-13-4', 'Wandering the Western Ghats', 'wandering-the-western-ghats', 'Treks, trails and monsoon towns along India''s green spine.', 'A field guide and travelogue across six states of the Western Ghats.', 'kabir-menon', 'northstar-books', 'travel', 'PAPERBACK', 'English', 232, 379.00, 45, 4.20, 38, 95, DATE '2025-07-07', 3),
    ('main-catalogue', '978-93-90001-14-1', 'Letters to My Younger Self', 'letters-to-my-younger-self', 'Tender, funny letters about growing up between two cities.', 'A memoir in letters on family, ambition and coming home.', 'nandita-bose', 'lotus-leaf-press', 'memoir', 'PAPERBACK', 'English', 198, 319.00, 50, 4.50, 52, 140, DATE '2025-11-03', 3),
    ('main-catalogue', '978-93-90001-15-8', 'The Curious Universe', 'the-curious-universe', 'Black holes, dark matter and the questions that keep scientists awake.', 'Popular science that explains the cosmos without equations.', 'arvind-rao', 'abc-publishers', 'science', 'PAPERBACK', 'English', 336, 429.00, 60, 4.40, 88, 260, DATE '2025-05-22', 3),
    ('main-catalogue', '978-93-90001-16-5', 'Quiet Rivers', 'quiet-rivers', 'Poems of rain, rivers and quiet mornings.', 'A debut collection of sixty short poems.', 'ira-kapoor', 'banyan-house', 'poetry', 'PAPERBACK', 'English', 120, 199.00, 80, 4.10, 29, 70, DATE '2024-03-21', 3),
    ('main-catalogue', '978-93-90001-17-2', 'Meditations for the Modern Mind', 'meditations-for-the-modern-mind', 'Short daily reflections on stoicism and simplicity.', 'Ancient philosophy made practical for busy modern lives.', 'daniel-reed', 'abc-publishers', 'philosophy', 'EBOOK', 'English', 190, 129.00, 9999, 4.30, 45, 160, DATE '2025-10-10', 0),
    ('main-catalogue', '978-93-90001-18-9', 'Hindi in 30 Days', 'hindi-in-30-days', 'Speak everyday Hindi in a month with 30 bite-sized lessons.', 'Dialogues, vocabulary drills and pronunciation guides for beginners.', 'sunita-verma', 'lotus-leaf-press', 'language-learning', 'PAPERBACK', 'English', 180, 249.00, 100, 4.20, 61, 210, DATE '2024-06-15', 3),
    ('main-catalogue', '978-93-90001-19-6', 'Gulmohar Ki Chhaon', 'gulmohar-ki-chhaon', 'A small-town Hindi love story under the gulmohar trees.', 'Two childhood friends reunite in Bhopal after twenty years.', 'devika-nair', 'peacock-prints', 'romance', 'PAPERBACK', 'Hindi', 210, 220.00, 70, 4.40, 47, 130, DATE '2025-08-20', 4),
    ('main-catalogue', '978-93-90001-20-2', 'Ink and Thunder', 'ink-and-thunder', 'A graphic novel about a monsoon superhero in Mumbai.', 'Full-colour graphic novel, volume one of the Ink and Thunder saga.', 'rohan-das', 'northstar-books', 'comics-graphic-novels', 'PAPERBACK', 'English', 160, 499.00, 35, 4.60, 58, 175, DATE '2026-09-30', 4),
    ('main-catalogue', '978-93-90001-21-9', 'Starlight Academy', 'starlight-academy', 'Five misfits, one boarding school, and a sky full of secrets.', 'Young-adult adventure about friendship and finding your own light.', 'emily-parker', 'banyan-house', 'young-adult', 'PAPERBACK', 'English', 304, 289.00, 75, 4.30, 66, 205, DATE '2025-12-12', 3),
    ('main-catalogue', '978-93-90001-22-6', 'The Silent Prayer', 'the-silent-prayer', 'Reflections on prayer, silence and inner peace across traditions.', 'Contemplative essays drawing on many faiths.', 'pranav-joshi', 'lotus-leaf-press', 'religion', 'PAPERBACK', 'English', 168, 199.00, 40, 4.00, 22, 60, DATE '2024-01-26', 3),
    ('main-catalogue', '978-93-90001-23-3', 'Steel and Silk', 'steel-and-silk', 'The life of a textile mill worker who built a global brand.', 'An authorised biography of grit, reinvention and craft.', 'farah-qureshi', 'northstar-books', 'biography', 'HARDCOVER', 'English', 400, 649.00, 30, 4.50, 34, 115, DATE '2025-02-28', 5),
    ('main-catalogue', '978-93-90001-24-0', 'Curtain Call', 'curtain-call', 'Five short plays about families, festivals and farewells.', 'A collection of one-act plays for stage and classroom.', 'ira-kapoor', 'banyan-house', 'drama', 'PAPERBACK', 'English', 220, 279.00, 25, 3.90, 18, 40, DATE '2024-09-09', 4),
    ('members-exclusives', '978-93-90001-25-7', 'The Art of Focus - Collector''s Edition', 'the-art-of-focus-collectors-edition', 'Clothbound collector''s edition with a bonus focus journal.', 'Members-only hardcover edition of The Art of Focus.', 'arjun-patel', 'abc-publishers', 'self-help', 'HARDCOVER', 'English', 260, 899.00, 15, 4.90, 12, 30, DATE '2025-12-01', 5),
    ('members-exclusives', '978-93-90001-26-4', 'Beneath the Stars - Signed Edition', 'beneath-the-stars-signed-edition', 'Signed hardcover with exclusive star-map endpapers.', 'Members-only signed edition of Beneath the Stars.', 'jessica-martin', 'banyan-house', 'romance', 'HARDCOVER', 'English', 288, 999.00, 10, 5.00, 6, 12, DATE '2026-02-14', 5)
) AS v(catalog_slug, isbn, title, slug, short_description, description, author_slug, publisher_slug, category_slug,
       book_format, language, page_count, price, stock_quantity, rating_average, rating_count, copies_sold,
       published_date, delivery_days)
JOIN catalogs cat ON cat.slug = v.catalog_slug
JOIN authors a ON a.slug = v.author_slug
JOIN publishers p ON p.slug = v.publisher_slug
JOIN categories c ON c.slug = v.category_slug
WHERE NOT EXISTS (SELECT 1 FROM books b WHERE b.isbn = v.isbn);

-- ---------- Book tags (book_categories): primary + parent + extra tags ----------
INSERT INTO book_categories (book_id, category_id)
SELECT b.id, c.id
FROM (VALUES
    ('the-art-of-focus', 'self-help'), ('the-art-of-focus', 'non-fiction'),
    ('the-art-of-learning', 'self-help'), ('the-art-of-learning', 'non-fiction'),
    ('the-path-to-success', 'self-help'), ('the-path-to-success', 'non-fiction'),
    ('the-midnight-hour', 'mystery'), ('the-midnight-hour', 'fiction'), ('the-midnight-hour', 'thriller'), ('the-midnight-hour', 'horror'),
    ('beneath-the-stars', 'romance'), ('beneath-the-stars', 'fiction'), ('beneath-the-stars', 'drama'),
    ('the-final-frontier', 'science-fiction'), ('the-final-frontier', 'fiction'), ('the-final-frontier', 'thriller'),
    ('joy-of-minimalism', 'self-help'), ('joy-of-minimalism', 'non-fiction'),
    ('the-vanishing-house', 'mystery'), ('the-vanishing-house', 'fiction'), ('the-vanishing-house', 'horror'),
    ('the-lost-kitten', 'childrens'), ('the-lost-kitten', 'fiction'),
    ('dragons-of-eldoria', 'fantasy'), ('dragons-of-eldoria', 'fiction'),
    ('the-last-maharajas-court', 'historical'), ('the-last-maharajas-court', 'fiction'), ('the-last-maharajas-court', 'romance'),
    ('spice-routes', 'cooking'), ('spice-routes', 'non-fiction'), ('spice-routes', 'travel'),
    ('wandering-the-western-ghats', 'travel'), ('wandering-the-western-ghats', 'non-fiction'),
    ('letters-to-my-younger-self', 'memoir'), ('letters-to-my-younger-self', 'non-fiction'),
    ('the-curious-universe', 'science'), ('the-curious-universe', 'non-fiction'),
    ('quiet-rivers', 'poetry'), ('quiet-rivers', 'fiction'),
    ('meditations-for-the-modern-mind', 'philosophy'), ('meditations-for-the-modern-mind', 'non-fiction'), ('meditations-for-the-modern-mind', 'self-help'),
    ('hindi-in-30-days', 'language-learning'), ('hindi-in-30-days', 'non-fiction'),
    ('gulmohar-ki-chhaon', 'romance'), ('gulmohar-ki-chhaon', 'fiction'),
    ('ink-and-thunder', 'comics-graphic-novels'), ('ink-and-thunder', 'fiction'),
    ('starlight-academy', 'young-adult'), ('starlight-academy', 'fiction'), ('starlight-academy', 'fantasy'),
    ('the-silent-prayer', 'religion'), ('the-silent-prayer', 'non-fiction'),
    ('steel-and-silk', 'biography'), ('steel-and-silk', 'non-fiction'),
    ('curtain-call', 'drama'), ('curtain-call', 'fiction'),
    ('the-art-of-focus-collectors-edition', 'self-help'), ('the-art-of-focus-collectors-edition', 'non-fiction'),
    ('beneath-the-stars-signed-edition', 'romance'), ('beneath-the-stars-signed-edition', 'fiction')
) AS m(book_slug, category_slug)
JOIN books b ON b.slug = m.book_slug
JOIN categories c ON c.slug = m.category_slug
WHERE NOT EXISTS (SELECT 1 FROM book_categories bc WHERE bc.book_id = b.id AND bc.category_id = c.id);

-- ---------- Coupons ----------
INSERT INTO coupons (code, description, discount_type, discount_value, max_discount, min_order_amount,
                     valid_from, valid_to, usage_limit, per_user_limit, used_count, active)
SELECT v.code, v.description, v.discount_type, v.discount_value, v.max_discount, v.min_order_amount,
       v.valid_from, v.valid_to, v.usage_limit, v.per_user_limit, 0, v.active
FROM (VALUES
    ('WELCOME100', 'Flat Rs 100 off on orders of Rs 499 or more (once per customer)', 'FLAT', 100.00, CAST(NULL AS NUMERIC(10,2)), 499.00,
        TIMESTAMP WITH TIME ZONE '2026-01-01 00:00:00+05:30', TIMESTAMP WITH TIME ZONE '2027-12-31 23:59:59+05:30', CAST(NULL AS INTEGER), 1, TRUE),
    ('READ10', '10% off up to Rs 150 on orders of Rs 299 or more', 'PERCENT', 10.00, 150.00, 299.00,
        TIMESTAMP WITH TIME ZONE '2026-01-01 00:00:00+05:30', TIMESTAMP WITH TIME ZONE '2027-12-31 23:59:59+05:30', CAST(NULL AS INTEGER), CAST(NULL AS INTEGER), TRUE),
    ('BOOKWORM20', '20% off up to Rs 300 on orders of Rs 999 or more', 'PERCENT', 20.00, 300.00, 999.00,
        TIMESTAMP WITH TIME ZONE '2026-01-01 00:00:00+05:30', TIMESTAMP WITH TIME ZONE '2027-12-31 23:59:59+05:30', 500, 2, TRUE),
    ('EXPIRED50', 'Expired Rs 50 off (for testing)', 'FLAT', 50.00, CAST(NULL AS NUMERIC(10,2)), 0.00,
        TIMESTAMP WITH TIME ZONE '2025-01-01 00:00:00+05:30', TIMESTAMP WITH TIME ZONE '2025-12-31 23:59:59+05:30', CAST(NULL AS INTEGER), CAST(NULL AS INTEGER), TRUE)
) AS v(code, description, discount_type, discount_value, max_discount, min_order_amount, valid_from, valid_to,
       usage_limit, per_user_limit, active)
WHERE NOT EXISTS (SELECT 1 FROM coupons c WHERE c.code = v.code);

-- ---------- Users, wallets, addresses ----------
INSERT INTO users (email, password_hash, first_name, last_name, phone, role, enabled)
SELECT 'admin@bookworm.in', '$2a$10$IoCZYDNUEQTOw/wvAFgTKui89MeX8QsySob0.FaCbzi4Ke.fFASwy', 'Asha', 'Admin', '9000000001', 'ADMIN', TRUE
WHERE NOT EXISTS (SELECT 1 FROM users WHERE email = 'admin@bookworm.in');

INSERT INTO users (email, password_hash, first_name, last_name, phone, role, enabled)
SELECT 'reader@bookworm.in', '$2a$10$tiCB0cqajGyw4DoGQA95tepsbOtMfcLxvSBn9s.I7YDOa/2BzLBYm', 'Riya', 'Sharma', '9876543210', 'CUSTOMER', TRUE
WHERE NOT EXISTS (SELECT 1 FROM users WHERE email = 'reader@bookworm.in');

INSERT INTO wallets (user_id, balance, gift_points)
SELECT u.id, 0.00, 0 FROM users u
WHERE u.email = 'admin@bookworm.in' AND NOT EXISTS (SELECT 1 FROM wallets w WHERE w.user_id = u.id);

INSERT INTO wallets (user_id, balance, gift_points)
SELECT u.id, 2000.00, 200 FROM users u
WHERE u.email = 'reader@bookworm.in' AND NOT EXISTS (SELECT 1 FROM wallets w WHERE w.user_id = u.id);

INSERT INTO wallet_transactions (wallet_id, txn_type, amount, balance_after, reference, description)
SELECT w.id, 'TOP_UP', 2000.00, 2000.00, 'SEED-TOPUP', 'Seed wallet top-up'
FROM wallets w JOIN users u ON u.id = w.user_id
WHERE u.email = 'reader@bookworm.in'
  AND NOT EXISTS (SELECT 1 FROM wallet_transactions t WHERE t.wallet_id = w.id AND t.reference = 'SEED-TOPUP');

INSERT INTO gift_point_transactions (wallet_id, order_id, txn_type, points, balance_after, description)
SELECT w.id, NULL, 'WELCOME_BONUS', 50, 50, 'Welcome bonus'
FROM wallets w JOIN users u ON u.id = w.user_id
WHERE u.email = 'reader@bookworm.in'
  AND NOT EXISTS (SELECT 1 FROM gift_point_transactions t WHERE t.wallet_id = w.id AND t.txn_type = 'WELCOME_BONUS');

INSERT INTO gift_point_transactions (wallet_id, order_id, txn_type, points, balance_after, description)
SELECT w.id, NULL, 'ADJUSTMENT', 150, 200, 'Seed loyalty credit'
FROM wallets w JOIN users u ON u.id = w.user_id
WHERE u.email = 'reader@bookworm.in'
  AND NOT EXISTS (SELECT 1 FROM gift_point_transactions t WHERE t.wallet_id = w.id AND t.txn_type = 'ADJUSTMENT');

INSERT INTO addresses (user_id, first_name, last_name, line1, line2, city, state, pincode, country, phone, email, is_default)
SELECT u.id, 'Riya', 'Sharma', '12 MG Road', 'Near Trinity Metro', 'Bengaluru', 'Karnataka', '560001', 'India', '9876543210', 'reader@bookworm.in', TRUE
FROM users u WHERE u.email = 'reader@bookworm.in'
  AND NOT EXISTS (SELECT 1 FROM addresses a WHERE a.user_id = u.id AND a.pincode = '560001');

INSERT INTO addresses (user_id, first_name, last_name, line1, line2, city, state, pincode, country, phone, email, is_default)
SELECT u.id, 'Riya', 'Sharma', '4 Marine Drive', 'Flat 7B', 'Mumbai', 'Maharashtra', '400001', 'India', '9876543210', 'reader@bookworm.in', FALSE
FROM users u WHERE u.email = 'reader@bookworm.in'
  AND NOT EXISTS (SELECT 1 FROM addresses a WHERE a.user_id = u.id AND a.pincode = '400001');

-- ---------- Historical delivered order for the demo customer ----------
-- Joy of Minimalism x1 = 149.00, LOCAL zone (560001) charge 30.00 (below free threshold),
-- tax 5% of 149.00 = 7.45, total 186.45, points earned floor(186.45/100) = 1.
INSERT INTO orders (order_number, user_id, store_id, status, item_count, subtotal, coupon_id, coupon_code,
                    coupon_discount, points_redeemed, points_discount, taxable_amount, tax_rate_percent, tax_amount,
                    delivery_charge, total_amount, points_earned, ship_first_name, ship_last_name, ship_line1,
                    ship_line2, ship_city, ship_state, ship_pincode, ship_country, ship_phone, ship_email,
                    shipping_zone, estimated_delivery_date, placed_at, confirmed_at, shipped_at, delivered_at)
SELECT 'BW-20261115-000001', u.id, s.id, 'DELIVERED', 1, 149.00, NULL, NULL,
       0.00, 0, 0.00, 149.00, 5.00, 7.45,
       30.00, 186.45, 1, 'Riya', 'Sharma', '12 MG Road',
       'Near Trinity Metro', 'Bengaluru', 'Karnataka', '560001', 'India', '9876543210', 'reader@bookworm.in',
       'LOCAL', DATE '2026-11-17',
       TIMESTAMP WITH TIME ZONE '2026-11-15 10:00:00+05:30', TIMESTAMP WITH TIME ZONE '2026-11-15 10:02:00+05:30',
       TIMESTAMP WITH TIME ZONE '2026-11-16 09:00:00+05:30', TIMESTAMP WITH TIME ZONE '2026-11-17 15:30:00+05:30'
FROM users u, stores s
WHERE u.email = 'reader@bookworm.in' AND s.code = 'BW-ONLINE'
  AND NOT EXISTS (SELECT 1 FROM orders o WHERE o.order_number = 'BW-20261115-000001');

INSERT INTO order_items (order_id, book_id, title, author_name, book_format, cover_url, unit_price, quantity, line_total)
SELECT o.id, b.id, b.title, a.name, b.book_format, b.cover_front_url, 149.00, 1, 149.00
FROM orders o, books b JOIN authors a ON a.id = b.author_id
WHERE o.order_number = 'BW-20261115-000001' AND b.slug = 'joy-of-minimalism'
  AND NOT EXISTS (SELECT 1 FROM order_items oi WHERE oi.order_id = o.id);

INSERT INTO order_status_history (order_id, from_status, to_status, note, changed_by_user_id, changed_at)
SELECT o.id, v.from_status, v.to_status, v.note, NULL, v.changed_at
FROM (VALUES
    (CAST(NULL AS VARCHAR(20)), 'PENDING_PAYMENT', 'Order placed', TIMESTAMP WITH TIME ZONE '2026-11-15 10:00:00+05:30'),
    ('PENDING_PAYMENT', 'CONFIRMED', 'Payment successful', TIMESTAMP WITH TIME ZONE '2026-11-15 10:02:00+05:30'),
    ('CONFIRMED', 'SHIPPED', 'Handed to BookWorm Express', TIMESTAMP WITH TIME ZONE '2026-11-16 09:00:00+05:30'),
    ('SHIPPED', 'DELIVERED', 'Delivered', TIMESTAMP WITH TIME ZONE '2026-11-17 15:30:00+05:30')
) AS v(from_status, to_status, note, changed_at)
JOIN orders o ON o.order_number = 'BW-20261115-000001'
WHERE NOT EXISTS (SELECT 1 FROM order_status_history h WHERE h.order_id = o.id);

INSERT INTO payments (order_id, user_id, payment_method, status, amount, currency, transaction_ref, upi_id_masked,
                      initiated_at, completed_at)
SELECT o.id, o.user_id, 'UPI', 'SUCCESS', 186.45, 'INR', 'TXNSEED0000001', 'ri****@okaxis',
       TIMESTAMP WITH TIME ZONE '2026-11-15 10:01:00+05:30', TIMESTAMP WITH TIME ZONE '2026-11-15 10:02:00+05:30'
FROM orders o
WHERE o.order_number = 'BW-20261115-000001'
  AND NOT EXISTS (SELECT 1 FROM payments p WHERE p.transaction_ref = 'TXNSEED0000001');

INSERT INTO shipments (order_id, shipment_type, status, carrier, tracking_number, zone, shipping_charge,
                       destination_pincode, estimated_delivery_date, shipped_at, delivered_at)
SELECT o.id, 'FORWARD', 'DELIVERED', 'BookWorm Express', 'BWTRK0000000001', 'LOCAL', 30.00, '560001',
       DATE '2026-11-17', TIMESTAMP WITH TIME ZONE '2026-11-16 09:00:00+05:30',
       TIMESTAMP WITH TIME ZONE '2026-11-17 15:30:00+05:30'
FROM orders o
WHERE o.order_number = 'BW-20261115-000001'
  AND NOT EXISTS (SELECT 1 FROM shipments s WHERE s.tracking_number = 'BWTRK0000000001');

INSERT INTO reviews (book_id, user_id, rating, review_text, verified_purchase)
SELECT b.id, u.id, 5, 'A calm, practical read. Loved the decluttering checklists!', TRUE
FROM books b, users u
WHERE b.slug = 'joy-of-minimalism' AND u.email = 'reader@bookworm.in'
  AND NOT EXISTS (SELECT 1 FROM reviews r WHERE r.book_id = b.id AND r.user_id = u.id);

INSERT INTO author_follows (user_id, author_id)
SELECT u.id, a.id FROM users u, authors a
WHERE u.email = 'reader@bookworm.in' AND a.slug = 'daniel-reed'
  AND NOT EXISTS (SELECT 1 FROM author_follows f WHERE f.user_id = u.id AND f.author_id = a.id);
