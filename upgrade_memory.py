import sqlite3
from pathlib import Path

db = Path("dream_memory.db")
conn = sqlite3.connect(db)

conn.execute("""
CREATE TABLE IF NOT EXISTS conversations (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    title TEXT NOT NULL DEFAULT 'New Chat',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
)
""")

columns = [
    row[1] for row in
    conn.execute("PRAGMA table_info(chat_messages)").fetchall()
]

if "conversation_id" not in columns:
    conn.execute(
        "ALTER TABLE chat_messages ADD COLUMN conversation_id INTEGER"
    )

count = conn.execute(
    "SELECT COUNT(*) FROM conversations"
).fetchone()[0]

if count == 0:
    conn.execute(
        "INSERT INTO conversations (title) VALUES (?)",
        ("Previous Chat",)
    )

default_id = conn.execute(
    "SELECT id FROM conversations ORDER BY id LIMIT 1"
).fetchone()[0]

conn.execute("""
UPDATE chat_messages
SET conversation_id = ?
WHERE conversation_id IS NULL
""", (default_id,))

conn.execute("""
CREATE INDEX IF NOT EXISTS idx_chat_conversation
ON chat_messages(conversation_id, id)
""")

conn.commit()

print("Database upgrade successful!")
print("Conversations:", conn.execute(
    "SELECT COUNT(*) FROM conversations"
).fetchone()[0])
print("Saved messages:", conn.execute(
    "SELECT COUNT(*) FROM chat_messages"
).fetchone()[0])

conn.close()
