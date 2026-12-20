from pathlib import Path

p = Path("app.py")
s = p.read_text()

marker = '        columns = ['
if 'CREATE TABLE IF NOT EXISTS personal_memories' not in s:
    if marker not in s:
        raise SystemExit("ERROR: Database insertion point not found.")
    s = s.replace(marker, '''        conn.execute("""
            CREATE TABLE IF NOT EXISTS personal_memories (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                category TEXT NOT NULL DEFAULT 'general',
                content TEXT NOT NULL,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
        """)

''' + marker, 1)

route_marker = '@app.route("/conversations", methods=["GET", "POST"])'
if '@app.route("/memories"' not in s:
    if route_marker not in s:
        raise SystemExit("ERROR: API insertion point not found.")
    routes = '''

@app.route("/memories", methods=["GET", "POST"])
def personal_memories():
    if request.method == "POST":
        data = request.get_json(silent=True) or {}
        content = str(data.get("content", "")).strip()
        category = str(data.get("category", "general")).strip() or "general"

        if not content:
            return jsonify({"error": "Memory content is required"}), 400
        if len(content) > 500:
            return jsonify({"error": "Memory must be 500 characters or less"}), 400
        if len(category) > 40:
            return jsonify({"error": "Category too long"}), 400

        with get_db() as conn:
            cursor = conn.execute(
                "INSERT INTO personal_memories (category, content) VALUES (?, ?)",
                (category, content)
            )
            memory_id = cursor.lastrowid

        return jsonify({
            "success": True,
            "id": memory_id,
            "category": category,
            "content": content
        }), 201

    with get_db() as conn:
        rows = conn.execute("""
            SELECT id, category, content, created_at
            FROM personal_memories ORDER BY id DESC
        """).fetchall()

    return jsonify({"memories": [dict(r) for r in rows]})


@app.route("/memories/<int:memory_id>", methods=["DELETE"])
def delete_personal_memory(memory_id):
    with get_db() as conn:
        cursor = conn.execute(
            "DELETE FROM personal_memories WHERE id = ?", (memory_id,)
        )
        if cursor.rowcount == 0:
            return jsonify({"error": "Memory not found"}), 404

    return jsonify({"success": True, "deleted_id": memory_id})


'''
    s = s.replace(route_marker, routes + route_marker, 1)

p.write_text(s)
print("DREAM Memory 2.0 database and APIs added!")
