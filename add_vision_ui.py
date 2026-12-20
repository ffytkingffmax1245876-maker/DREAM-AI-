from pathlib import Path

p = Path("templates/index.html")
s = p.read_text()

if 'id="visionInput"' in s:
    print("Vision UI already exists!")
    raise SystemExit

html = r'''
<div style="margin-top:12px;padding:12px;background:#111c30;border:1px solid #00eaff;border-radius:12px;">
  <h3 style="color:#00eaff;margin-top:0;">📷 DREAM VISION AI</h3>

  <input id="visionInput" type="file" accept="image/png,image/jpeg,image/webp"
    onchange="previewVisionImage()">

  <div id="visionPreview" style="margin-top:10px;"></div>

  <input id="visionPrompt" placeholder="Ask DREAM about this image..."
    value="Describe this image."
    style="width:100%;padding:10px;margin-top:10px;box-sizing:border-box;">

  <button onclick="analyzeVisionImage()" style="margin-top:10px;">
    🔍 ANALYZE IMAGE
  </button>

  <div id="visionResult" style="white-space:pre-wrap;color:white;margin-top:12px;"></div>
</div>
'''

js = r'''

// ===== DREAM VISION AI =====
function previewVisionImage(){
  const file = document.getElementById('visionInput').files[0];
  const preview = document.getElementById('visionPreview');
  preview.replaceChildren();

  if(!file) return;

  if(!['image/jpeg','image/png','image/webp'].includes(file.type)){
    alert('Please select a JPG, PNG or WEBP image.');
    document.getElementById('visionInput').value = '';
    return;
  }

  if(file.size > 8 * 1024 * 1024){
    alert('Image must be smaller than 8 MB.');
    document.getElementById('visionInput').value = '';
    return;
  }

  const img = document.createElement('img');
  img.src = URL.createObjectURL(file);
  img.style.cssText = 'max-width:100%;max-height:250px;border-radius:10px;';
  preview.appendChild(img);
}

async function analyzeVisionImage(){
  const file = document.getElementById('visionInput').files[0];
  const prompt = document.getElementById('visionPrompt').value.trim();
  const result = document.getElementById('visionResult');

  if(!file){
    alert('Please select an image first.');
    return;
  }

  result.textContent = 'DREAM is analyzing your image...';

  const form = new FormData();
  form.append('image', file);
  form.append('prompt', prompt || 'Describe this image.');

  try{
    const response = await fetch('/analyze-image', {
      method:'POST',
      body:form
    });

    const data = await response.json();

    if(!response.ok){
      result.textContent = data.error || 'Image analysis failed.';
      return;
    }

    result.textContent = 'DREAM: ' + data.reply;
  }catch(error){
    result.textContent = 'Could not connect to DREAM.';
  }
}

'''

s = s.replace('<script>', '<script>\n' + js, 1)
s = s.replace('<input id="message"', html + '\n<input id="message"', 1)

p.write_text(s)
print("DREAM Vision UI added!")
