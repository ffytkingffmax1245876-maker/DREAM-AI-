from pathlib import Path

p = Path("app.py")
s = p.read_text()

if "/generate-image" in s:
    print("Image generation endpoint already exists.")
    raise SystemExit

route = r'''

@app.route("/generate-image", methods=["POST"])
def generate_image():
    if not API_KEY:
        return jsonify({"error": "Gemini API key is not configured."}), 503

    prompt = (request.get_json(silent=True) or {}).get("prompt", "").strip()

    if not prompt:
        return jsonify({"error": "Please enter an image prompt."}), 400

    if len(prompt) > 1000:
        return jsonify({"error": "Prompt is too long. Maximum 1000 characters."}), 400

    model = "gemini-3.1-flash-image"
    url = (
        "https://generativelanguage.googleapis.com/"
        f"v1beta/models/{model}:generateContent"
    )

    payload = {
        "contents": [{
            "parts": [{"text": prompt}]
        }],
        "generationConfig": {
            "responseModalities": ["TEXT", "IMAGE"]
        }
    }

    try:
        response = requests.post(
            url,
            headers={
                "x-goog-api-key": API_KEY,
                "Content-Type": "application/json"
            },
            json=payload,
            timeout=120
        )

        if response.status_code != 200:
            print("Image generation API error:", response.status_code,
                  response.text[:1000])
            return jsonify({
                "error": "Image generation unavailable. Check model access, API quota and billing."
            }), 502

        data = response.json()
        parts = data["candidates"][0]["content"]["parts"]

        for part in parts:
            inline = part.get("inlineData") or part.get("inline_data")
            if inline and inline.get("data"):
                import base64
                image_bytes = base64.b64decode(inline["data"])

                from pathlib import Path
                import uuid

                folder = Path(app.static_folder) / "generated"
                folder.mkdir(parents=True, exist_ok=True)

                filename = f"dream_{uuid.uuid4().hex}.png"
                (folder / filename).write_bytes(image_bytes)

                return jsonify({
                    "status": "success",
                    "image_url": f"/static/generated/{filename}"
                })

        return jsonify({"error": "The model did not return an image."}), 502

    except requests.Timeout:
        return jsonify({"error": "Image generation timed out. Please try again."}), 504
    except Exception as e:
        print("Generation error:", type(e).__name__)
        return jsonify({"error": "DREAM could not generate the image."}), 500

'''

s += route
p.write_text(s)
print("DREAM image generation backend added.")
