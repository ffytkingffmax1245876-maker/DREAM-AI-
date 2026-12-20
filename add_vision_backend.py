from pathlib import Path

p = Path("app.py")
s = p.read_text()

if "def analyze_image():" in s:
    print("Vision backend already exists!")
    raise SystemExit

s = s.replace(
    "import os\n",
    "import os\nimport base64\nfrom io import BytesIO\nfrom PIL import Image, UnidentifiedImageError\n",
    1
)

s = s.replace(
    "app = Flask(__name__)\n",
    "app = Flask(__name__)\napp.config['MAX_CONTENT_LENGTH'] = 8 * 1024 * 1024\n",
    1
)

route = r'''

@app.route("/analyze-image", methods=["POST"])
def analyze_image():
    if not API_KEY:
        return jsonify({"error": "Gemini API key is not configured."}), 503

    uploaded = request.files.get("image")
    if not uploaded:
        return jsonify({"error": "Please upload an image."}), 400

    prompt = request.form.get(
        "prompt", "Describe this image in detail."
    ).strip()

    try:
        raw = uploaded.read()
        if not raw:
            return jsonify({"error": "The image is empty."}), 400

        try:
            img = Image.open(BytesIO(raw))
            img.verify()
            img = Image.open(BytesIO(raw))
            img = img.convert("RGB")
            img.thumbnail((1600, 1600))
        except (UnidentifiedImageError, OSError, ValueError):
            return jsonify({"error": "Invalid or unsupported image."}), 400

        output = BytesIO()
        img.save(output, format="JPEG", quality=85)
        image_data = base64.b64encode(output.getvalue()).decode("ascii")

        url = (
            "https://generativelanguage.googleapis.com/"
            f"v1beta/models/{MODEL}:generateContent"
        )

        payload = {
            "contents": [{
                "parts": [
                    {"text": prompt},
                    {
                        "inline_data": {
                            "mime_type": "image/jpeg",
                            "data": image_data
                        }
                    }
                ]
            }],
            "generationConfig": {
                "temperature": 0.4,
                "maxOutputTokens": 1024
            }
        }

        response = requests.post(
            url,
            headers={
                "x-goog-api-key": API_KEY,
                "Content-Type": "application/json"
            },
            json=payload,
            timeout=90
        )

        if response.status_code != 200:
            print("Vision API error:", response.status_code,
                  response.text[:1000])
            return jsonify({
                "error": "Image analysis failed. Check Gemini model access or quota."
            }), 502

        result = response.json()
        answer = result["candidates"][0]["content"]["parts"][0]["text"]

        return jsonify({"reply": answer, "status": "success"})

    except requests.Timeout:
        return jsonify({"error": "Image analysis timed out."}), 504
    except Exception as e:
        print("Vision error:", type(e).__name__)
        return jsonify({"error": "DREAM could not analyze this image."}), 500

'''

marker = '\nif __name__ == "__main__":'
if marker not in s:
    print("Could not find insertion point. No route added.")
    raise SystemExit(1)

s = s.replace(marker, route + marker, 1)
p.write_text(s)
print("DREAM Vision backend added!")
