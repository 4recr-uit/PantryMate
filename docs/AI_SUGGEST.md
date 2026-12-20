# PANTRYMATE — AI SUGGESTION SERVICE

> Tài liệu kỹ thuật tổng hợp quá trình thiết kế, triển khai, kiểm thử và tối ưu chức năng gợi ý món ăn bằng AI cho đồ án Android PantryMate. Cập nhật theo các kết quả thực tế được cung cấp đến ngày 19/12/2026.

> Phạm vi: tài liệu này tổng hợp kiến trúc, cấu trúc mã nguồn, thuật toán, định dạng dữ liệu, các lệnh vận hành và kết quả benchmark. Đây không phải bản sao nguyên văn của toàn bộ mã nguồn trên Azure VM; những phần chưa xác nhận đã triển khai được ghi rõ.

## 1. Tổng quan và mục tiêu

PantryMate là ứng dụng Android quản lý bếp chung, nguyên liệu, hạn sử dụng và danh sách đi chợ. Tính năng AI cần:

- Đọc danh sách nguyên liệu hiện có, số lượng, đơn vị và hạn sử dụng.
- Đề xuất tối đa **3 món ăn** trong mỗi yêu cầu khi có đủ ứng viên phù hợp.
- Ưu tiên tận dụng nguyên liệu sắp hết hạn; loại bỏ nguyên liệu hết hạn khỏi lượng tồn khả dụng.
- Cung cấp nguyên liệu cần dùng, nguyên liệu còn thiếu và hướng dẫn chế biến.
- Hỗ trợ người dùng xác nhận những nguyên liệu cần mua để đưa vào danh sách đi chợ của nhóm bếp.
- Trả về JSON để Kotlin/Retrofit có thể xử lý và hiển thị.
- Chạy Ollama trên Azure để chủ động quản lý chi phí và tài nguyên.

PantryMate sử dụng Ollama trên Azure kết hợp RAG, cơ sở dữ liệu vector, xử lý dữ liệu bằng Python và REST API. Firebase Authentication, Firestore, Room, WorkManager, MVVM và các thành phần Android còn lại không cần loại bỏ.

## 2. Công nghệ và lựa chọn model

| Thành phần | Công nghệ | Vai trò |
|---|---|---|
| Mobile | Kotlin, XML, MVVM, Retrofit (dự kiến) | Gửi inventory, nhận gợi ý |
| Authentication | Firebase Authentication | Xác thực ứng dụng; xác thực backend chưa hoàn tất |
| Application database | Firebase Firestore, Room | Tồn kho, nhóm bếp, danh sách đi chợ |
| Cloud hosting | Microsoft Azure Ubuntu VM | Chạy backend, vector database, inference |
| Inference server | Ollama | Quản lý và chạy các model |
| Generation | `qwen3:4b-instruct-2507-q4_K_M` | Chuẩn hóa/dịch offline, lời giải thích tùy chọn |
| Embedding | `qwen3-embedding:0.6b` | Truy xuất công thức theo ngữ nghĩa |
| Vector database | ChromaDB PersistentClient | Lưu vector embedding và metadata công thức |
| Data processing | Python 3.12, regex, fractions, JSON | Làm sạch, tách định lượng, chuẩn hóa nguyên liệu |
| Backend | FastAPI, Uvicorn, Pydantic | REST API và kiểm tra dữ liệu đầu vào/đầu ra |
| Recipe source | Wikibooks Cookbook | Nguồn dữ liệu công thức tham khảo |

### 2.1. Model đã cân nhắc

| Model | Kích thước bản tải Ollama được tham khảo | Nhận xét |
|---|---:|---|
| Qwen3 4B Instruct 2507 (Q4_K_M) | ~2,5 GB | Chọn làm Generation Model; non-thinking, chất lượng tiếng Việt tốt hơn 1.7B trong thử nghiệm |
| Qwen3 1.7B | ~1,4 GB | Đã benchmark, nhanh hơn nhưng nhiều lỗi ngôn ngữ và nội dung |
| Qwen3.5 2B | ~2,7–3,1 GB | Ứng viên khác, chưa benchmark |
| Qwen3.5 4B | ~3,3–4 GB | Ứng viên khác, chưa benchmark |
| Phi-4 Mini 3.8B | ~2,5 GB | Đã cân nhắc, chưa benchmark |
| Gemma 3 4B | ~3,4 GB | Đã cân nhắc, chưa benchmark |
| Gemma 3 1B | ~806 MB | Nhẹ nhưng có thể hạn chế về chất lượng |

Model embedding Qwen3-Embedding 0.6B tải khoảng 639 MB, vector mặc định 1.024 chiều. BGE-M3 cũng là một lựa chọn đa ngôn ngữ khác nhưng không được dùng trong triển khai hiện tại.

Các model chạy trên VM. Tuy nhiên hệ thống vẫn bị giới hạn bởi CPU, RAM, thời gian xử lý, request đồng thời và chi phí Azure. Không cần huấn luyện hoặc fine-tune model để thực hiện RAG cơ bản.

## 3. Azure VM và Ollama

### 3.1. Hạ tầng thực tế

| Thông tin | Giá trị |
|---|---|
| Hostname | `llm-host` |
| Tài khoản SSH | `azure` |
| Thư mục backend | `/home/azure/pantrymate-backend` |
| Cấu hình ban đầu | 2 vCPU, khoảng 3,8 GiB RAM khả dụng của VM 4 GB, không có swap |
| Cấu hình sau resize | `Standard_D2s_v5`: 2 vCPU, 8 GiB RAM |
| GPU | Không |
| Ollama API | `http://127.0.0.1:11434` |
| FastAPI thử nghiệm | `http://127.0.0.1:8000` |

Ban đầu, Qwen3 4B chạy riêng được nhưng pipeline dùng cả embedding và generation gây OOM. Nhật ký xác nhận `Out of memory: Killed process ... (llama-server)` và systemd tự khởi động lại Ollama. Sau khi resize VM lên 8 GB, các thử nghiệm RAG đã hoàn thành. Tăng RAM giải quyết áp lực bộ nhớ nhưng không trực tiếp tăng tốc độ inference vì số vCPU giữ nguyên.

Các lựa chọn Azure từng cân nhắc: B2s_v2 (2 vCPU/8 GB), B4ls_v2 (4/8), D2s_v5 (2/8) và D4s_v5 (4/16). B-Series sử dụng CPU credit; D-Series phù hợp hơn cho hiệu năng CPU ổn định. Hiện chưa cần nâng thêm VM cho bản demo truy xuất nhanh.

### 3.2. Lệnh cài đặt và kiểm tra

```bash
sudo apt update
sudo apt install -y curl jq python3 python3-venv
curl -fsSL https://ollama.com/install.sh | sh
sudo systemctl enable --now ollama

ollama pull qwen3:4b-instruct-2507-q4_K_M
ollama pull qwen3-embedding:0.6b
# Model đã dùng để so sánh tốc độ:
ollama pull qwen3:1.7b

ollama list
ollama ps
free -h
nproc
sudo systemctl status ollama --no-pager
curl http://127.0.0.1:11434/api/tags
```

Thiết lập giảm áp lực bộ nhớ được đề xuất và có thể giữ nếu đã áp dụng:

```ini
[Service]
Environment="OLLAMA_MAX_LOADED_MODELS=1"
Environment="OLLAMA_NUM_PARALLEL=1"
```

Đặt bằng `sudo systemctl edit ollama`, rồi `sudo systemctl daemon-reload` và `sudo systemctl restart ollama`. Có thể đặt `keep_alive=0` khi gọi embedding để giải phóng model sau truy vấn; đánh đổi là thời gian tải lại model ở request tiếp theo. Cấu hình thực tế cần kiểm tra bằng `systemctl show ollama -p Environment`.

Không public trực tiếp cổng Ollama 11434. Khi resize VM qua Azure Portal, Stop/deallocate trước nếu cần, chọn Size, Resize rồi Start. Các dữ liệu dự án nằm trên OS Disk nên resize không yêu cầu tạo lại embedding; địa chỉ IP động có thể thay đổi. Kiểm tra chi phí, Azure Credit và Auto-shutdown khi vận hành VM.

## 4. Kiến trúc hệ thống

### 4.1. Phiên bản RAG ban đầu

```text
Inventory (Android/Firestore)
         |
    FastAPI/Python
         |
 Qwen3-Embedding -> ChromaDB
         |
  Semantic + Hybrid Search
         |
  Top 3 công thức tham khảo
         |
 Qwen3 4B viết lại công thức
         |
  Pydantic JSON Validation
```

Ban đầu LLM sinh toàn bộ tên, mô tả, nguyên liệu, định lượng, nguyên liệu thiếu và hướng dẫn. JSON dài từng bị cắt khi chạm giới hạn output; lần sau tách thành ba lần gọi LLM, mỗi lần tạo một món và kiểm tra JSON riêng. Cách này thành công nhưng mất 8 phút 28 giây với 4B. Model nhỏ 1.7B nhanh hơn nhưng sinh thông tin sai. Vì vậy kiến trúc được thay đổi.

### 4.2. Kiến trúc cuối cùng (đã kiểm thử API nội bộ)

```text
OFFLINE DATA PIPELINE
Wikibooks -> Clean JSON -> Rule-based Parser -> Recipe Catalog
      |                        |                       |
      +-> Qwen3-Embedding -> ChromaDB             Translation Cache
                                                       ^
                                            Qwen3 4B dịch offline

ONLINE SUGGESTION PIPELINE
Android/REST request
       |
FastAPI (Pydantic, semaphore)
       |
Lọc tồn kho hết hạn, chuẩn hóa tên Anh–Việt
       |
Qwen3-Embedding -> ChromaDB (3.815 vectors)
       |
Top 500 semantic candidates -> lọc Recipe Catalog (1.302 món)
       |
Unit Converter + Ingredient Matcher
       |
Hybrid Ranking (query coverage, protein, expiry, quantity, semantic)
       |
Diversity Ranking + Translation Cache
       |
Top 3 món, nguyên liệu thiếu, hướng dẫn chế biến
       |
useAI=true? -> Qwen3 viết ngắn lý do gợi ý (1 request)
       |
JSON Response
```

`useAI=false` vẫn sử dụng embedding model để truy xuất ngữ nghĩa, chỉ bỏ bước LLM Generation tại runtime. Đây là chế độ khuyến nghị mặc định trên Android. `useAI=true` bổ sung giải thích cá nhân hóa, không sửa số lượng hay hướng dẫn chế biến đã được tính/lấy từ catalog. Theo định nghĩa chặt, chế độ nhanh là retrieval + ranking; chế độ có generation thực hiện pipeline RAG sinh nội dung.

## 5. Dataset và Data Ingestion

### 5.1. Nguồn dữ liệu

- Hugging Face: https://huggingface.co/datasets/gossminn/wikibooks-cookbook
- Nguồn gốc: https://en.wikibooks.org/wiki/Cookbook
- Dataset được công bố với giấy phép CC BY-SA 4.0.
- Dữ liệu chủ yếu là tiếng Anh, có URL công thức, tiêu đề, infobox và các dòng văn bản phân section.
- Giữ `sourceUrl`, `sourceName`, `license` trong kết quả. Cần tuân thủ yêu cầu ghi công và giấy phép khi chia sẻ dữ liệu chuyển đổi; chỉ lưu các trường nguồn không thay thế việc thực hiện đầy đủ nghĩa vụ giấy phép.

```bash
mkdir -p ~/pantrymate-backend/data/raw
cd ~/pantrymate-backend/data/raw
wget https://huggingface.co/datasets/gossminn/wikibooks-cookbook/resolve/main/recipes_parsed.mini.json
```

Dữ liệu gốc có top-level là `list`, mỗi bản ghi chứa `filename` và `recipe_data`. Trong `recipe_data` có `url`, `title`, `infobox` và `text_lines`. Mỗi text line gồm `text`, `line_type`, `section`; các section quan trọng: Ingredients, Procedure, Notes/tips/variations.

### 5.2. Cleaning và thống kê

Script `scripts/clean_recipes.py` trích xuất tiêu đề, nguyên liệu, bước chế biến, metadata, ghi chú; bỏ bản ghi thiếu tên/nguyên liệu/hướng dẫn hoặc trùng URL; cấp ID `recipe_XXXX` và giữ nguồn.

| Chỉ số thực tế | Kết quả |
|---|---:|
| Dữ liệu gốc | 3.895 bản ghi (khoảng 10 MB) |
| Công thức hợp lệ | 3.815 |
| Thiếu thông tin | 80 |
| Trùng lặp | 0 |
| Tỷ lệ giữ lại | 97,95% |
| File sạch | Khoảng 5,6 MB |

Định dạng `recipes_cleaned.json`:

```json
{
  "id": "recipe_0417",
  "name": "Breakfast Waffles",
  "category": "/wiki/Category:Waffle_recipes",
  "servings": null,
  "cookingTime": null,
  "difficulty": 3,
  "ingredients": ["3 eggs, separated", "1½ cups milk"],
  "steps": ["..."],
  "notes": [],
  "sourceUrl": "https://en.wikibooks.org/wiki/Cookbook:Breakfast_Waffles",
  "license": "CC-BY-SA-4.0"
}
```

Ví dụ trên rút gọn danh sách nguyên liệu/bước nấu, không phải bản ghi hoàn chỉnh.

### 5.3. Embedding và ChromaDB

`scripts/ingest_recipes.py` sử dụng Qwen3-Embedding 0.6B, nội dung embedding gồm tên món, nhóm món và danh sách nguyên liệu. Vector được lưu kèm JSON công thức và metadata trong ChromaDB.

- Collection: `pantrymate_recipes`.
- Persistence: `data/chroma_db/`.
- Index distance: cosine.
- Batch size: 16.
- ID dùng chung với dataset sạch để đối chiếu catalog và translation cache.
- Có cơ chế bỏ qua ID đã index, hỗ trợ chạy lại.

```bash
cd ~/pantrymate-backend
python3 -m venv .venv
source .venv/bin/activate
pip install chromadb ollama fastapi uvicorn pydantic
python3 scripts/clean_recipes.py
python3 scripts/ingest_recipes.py --limit 100
python3 scripts/search_recipes.py
python3 scripts/ingest_recipes.py --limit 0
```

Ingestion hoàn thành thực tế: **3.815 vectors**. Thay Generation Model, từ điển, catalog, bản dịch hoặc thuật toán ranking không yêu cầu re-embedding vì vector tài liệu gốc vẫn được dùng. Nếu đổi Embedding Model hoặc nội dung dùng tạo vector thì cần xây dựng index tương thích mới.

### 5.4. Truy xuất đa ngôn ngữ và vấn đề encoding

Semantic Search bằng tiếng Việt ban đầu hoạt động nhưng kết quả kém do kho dữ liệu chủ yếu tiếng Anh. Ví dụ truy vấn `Eggs, milk, wheat flour` có các kết quả waffles, crêpes; truy vấn tiếng Việt cho kết quả ít khớp hơn. Từ điển song ngữ chuyển `Trứng, sữa, bột mì` thành `eggs, milk, wheat flour`. Query embedding dùng chỉ dẫn tiếng Anh như `Instruct: Retrieve recipes using the available ingredients.\nQuery: ...`.

Lỗi trước đó khi nhập tiếng Việt qua SSH: `UnicodeEncodeError` và `UnicodeDecodeError` do byte đầu vào không hợp lệ, dù locale `C.UTF-8`. Đã kiểm tra locale, thử `stty iutf8`, copy/paste hoặc truyền chuỗi Unicode chuẩn từ Python. Truy xuất tiếng Việt đã hoạt động sau đó. Đây không phải lỗi ChromaDB.

## 6. Chuẩn hóa công thức ngoài thời gian request

### 6.1. Thử nghiệm chuẩn hóa bằng LLM

`scripts/normalize_recipes.py` dùng Structured Output/Pydantic để dịch tên, trích số lượng/đơn vị và dịch bước chế biến. Thử 3 công thức: Breakfast Waffles, Crêpes II và Chapati Za Maji. Một công thức bị loại do sai `sourceIndex`; hai công thức còn lại trả nhiều `quantity: null` dù nguồn có định lượng rõ. Thời gian hai bản ghi thành công là 251,78s và 383,75s.

Kết luận: không nên giao toàn bộ việc trích xuất định lượng cho LLM, đặc biệt trên VM CPU nhỏ. `scripts/fix_normalized_recipes.py` đã sửa thủ công ba công thức mẫu, giữ nguồn nguyên liệu và bản dịch. Không tự quy đổi gram sang milliliter, không bịa lượng của nguyên liệu thiếu định lượng. Hai bản dịch AI dài cần kiểm tra lại các bước gốc.

### 6.2. Rule-based Ingredient Parser

`services/ingredient_parser.py` và `scripts/auto_parse_recipes.py` xử lý 3.815 công thức bằng regex và `fractions.Fraction`:

- Tách số nguyên, số thập phân, phân số Unicode và hỗn số như `1½`.
- Nhận diện g/kg/ml/l/cup/tsp/tbsp/lb, số lượng piece và một số đơn vị khác.
- Parser V2 hỗ trợ ounce khối lượng (quy về gram), kích cỡ small/medium/large, ea., lon có định lượng metric trong ngoặc, clove/slice/pinch và các dạng gói/stalk/scoop cần xem xét.
- Giữ `sourceText`, `sourceIndex`, `nameEn`, `canonicalName`, `quantity`, `unit`, `parseStatus`, `requiresReview`, `optional`, `approximate` và `quantityRange` nếu xác định được.
- Không chọn một giá trị từ khoảng định lượng; `Salt to taste` vẫn có lượng `null`. Không coi đơn vị không cố định là khối lượng chuẩn.

| Chỉ số | Parser V1 | Parser V2 |
|---|---:|---:|
| Công thức | 3.815 | 3.815 |
| Dòng nguyên liệu | 33.570 | 33.570 |
| Parsed | 17.741 | 20.173 |
| Unknown | 15.829 | 13.397 |
| Tỷ lệ parse | 52,85% | 60,09% |
| Thời gian | 2,52s | 3,69s |

V2 xử lý thêm 2.432 dòng, tăng 7,24 điểm phần trăm; parse rate là tỷ lệ nhận diện định lượng, không phải độ chính xác đã xác minh. Audit V1 ghi nhận 382 công thức đạt 100%, 557 đạt 80–99%, 1.345 đạt 50–79% và 1.531 dưới 50%; nhiều dòng chưa rõ định lượng là muối, tiêu, dầu ăn, nước. Không ép parser đoán lượng để tăng tỷ lệ.

### 6.3. Từ điển và Recipe Catalog

`ingredient_aliases.json` ánh xạ tên Anh–Việt về canonical name; ví dụ `Trứng`/`egg`/`eggs` → `eggs`; `thịt heo`/`thịt lợn` → `pork`; `bột mì`/`all-purpose flour` → `wheat flour`. Script `expand_aliases.py` mở rộng thêm thịt, cá, rau, gia vị và biến thể. Không đánh đồng bơ với dầu, sữa bò với sữa thực vật, khối lượng với thể tích, hoặc các phần thịt khác nhau khi kiểm tra tồn kho. Khớp cùng nhóm protein chỉ dùng để đánh giá liên quan trong ranking.

`scripts/build_recipe_catalog.py` chọn công thức có ít nhất 3 dòng nguyên liệu và parse rate ≥ 80%, giữ nguyên 3 công thức tiếng Việt chuẩn hóa thủ công, không ghi đè chúng bằng parser.

| Catalog | Kết quả thực tế |
|---|---:|
| Tổng ứng viên | **1.302** |
| Tiếng Việt ban đầu | 3 |
| Tiếng Anh ban đầu | 1.299 |
| Loại do parse rate thấp | 2.400 |
| Loại do quá ít nguyên liệu | 113 |

Các nhóm phổ biến: Dessert 162, Cookie 59, Cake 58, Sauce 56, Meat 44, Bread 43, Chicken 42, Beverage 41, Rice 39, Soup 31, Pasta 29, Pancake 28, Salad 23, Pork 22. Catalog có nhiều nhóm món nhưng vẫn thiên về bánh/tráng miệng và ẩm thực quốc tế; có thể bổ sung dữ liệu món Việt được phép sử dụng trong tương lai.

```bash
python3 -m scripts.expand_aliases
python3 -m scripts.auto_parse_recipes
python3 -m scripts.audit_parsed_recipes
python3 -m scripts.build_recipe_catalog
```

## 7. Thuật toán Ingredient Matching, Expiry và Ranking

### 7.1. Unit Converter

`services/unit_converter.py` chuẩn hóa các đại lượng theo dimension:

| Dimension | Đơn vị chuẩn | Ví dụ |
|---|---|---|
| mass | g | 1 kg = 1000 g; 1 lb = 453,59237 g |
| volume | ml | 1 l = 1000 ml |
| count | piece | quả, cái, piece |
| Đơn vị khác | clove, slice, pinch | Chỉ so sánh tương thích |

Quy ước nấu ăn gần đúng: 1 cup = 240 ml, 1 tsp = 5 ml, 1 tbsp = 15 ml. Không đổi g↔ml nếu không có cơ sở quy đổi riêng cho nguyên liệu. Ví dụ 1 cup bột mì không thể so trực tiếp với 300 g bột mì. Các quy ước thể tích có thể khác theo nguồn, cần hiển thị/xác nhận khi sử dụng trong danh sách mua hàng.

Kiểm thử đã đạt: 1 l sữa cần dùng so với 500 ml tồn → thiếu 500 ml; 500g bột mì so với 300g → thiếu 200g; 3 quả trứng so với 5 quả → đủ; cup so với g → incompatible_unit.

### 7.2. Ingredient Matcher

`services/ingredient_matcher.py`:

1. Chuẩn hóa tên bằng alias.
2. Bỏ lượng tồn bằng 0 hoặc `daysUntilExpiry < 0`.
3. Gom các lô nguyên liệu cùng canonical name; cộng lượng tồn có dimension tương thích.
4. So sánh lượng cần với lượng có, tính lượng cần mua.
5. Giữ trạng thái không xác định nếu lượng hoặc đơn vị chưa thể so sánh.

| Status | Ý nghĩa |
|---|---|
| sufficient | Có đủ lượng theo đơn vị tương thích |
| missing | Không có nguyên liệu |
| insufficient | Có nhưng còn thiếu |
| incompatible_unit | Không thể so sánh đơn vị |
| unknown_quantity | Chưa xác định được lượng |

`missingQuantity = max(0, requiredQuantity - availableQuantity)` khi có dữ liệu tương thích. Các trường `missingQuantity: null`, đơn vị chưa quy đổi, dữ liệu tự động hoặc công thức chưa review phải yêu cầu xác nhận. Không tự động đưa nguyên liệu chưa xác minh vào danh sách đi chợ. Hiện module chưa xử lý đầy đủ các dòng trùng nguyên liệu trong cùng công thức, nguyên liệu tùy chọn và lựa chọn thay thế; nước/gia vị không có trong kho cũng có thể được xem là thiếu.

### 7.3. Hybrid Ranking theo các phiên bản

| Phiên bản | Công thức |
|---|---|
| Hybrid Search ban đầu | 70% ingredient query match + 30% semantic similarity |
| Optimized RAG V1 | 30% semantic + 30% ingredient coverage + 25% expiry + 15% quantity coverage |
| Ranking V2 (hiện tại) | 35% query coverage + 20% main ingredient + 15% ingredient coverage + 15% expiry + 10% quantity + 5% semantic |

Ranking V2 còn bổ sung điểm phạt thiếu nguyên liệu:

```python
missing_penalty = min(0.25, missing_count * 0.015)
final_score = max(0, final_score - missing_penalty)
```

Giải thích:

- Query coverage: số tên nguyên liệu có sẵn được công thức sử dụng chia cho số tên nguyên liệu có sẵn.
- Ingredient coverage: tỷ lệ nguyên liệu công thức khớp với kho.
- Quantity coverage: số nguyên liệu đủ lượng chia cho tổng dòng nguyên liệu công thức.
- Main ingredient: khớp nhóm protein (chicken/pork/beef/fish/shrimp); loại broth/stock/sauce/seasoning khỏi nhóm thịt. Chỉ dùng cho relevance, không khẳng định đủ định lượng. Nếu không có nhóm protein, dùng query coverage thay cho main score.
- Semantic score: `clamp(1 - cosine_distance, 0, 1)`.
- Expiry score: ưu tiên tận dụng lô còn trong ngưỡng 7 ngày; trọng số khẩn cấp `(7-daysUntilExpiry)/7`, tính tỷ lệ lượng lô được sử dụng với dimension tương thích, lô hết hạn sớm xét trước.
- Diversity: phạt mềm 0,12 điểm nếu món thuộc category đã chọn; không ép khác category khi thiếu ứng viên.

`services/recipe_ranker.py` triển khai các hàm trên. Trọng số là lựa chọn thử nghiệm chưa qua tối ưu thống kê. Khi có từ 3 ứng viên khớp nhóm nguyên liệu chính, ưu tiên chọn trong nhóm đó.

`services/optimized_rag.py` tạo embedding truy vấn, truy xuất Top 500 từ ChromaDB, lọc các ID có trong catalog, xếp hạng và chọn Top 3. Nếu không đủ ứng viên thì mở rộng số vector candidates, tối đa tổng số đã index. Khi thực sự không đủ món liên quan, trả ít hơn 3 thay vì bịa món hoặc cố lấp đầy. Hiện có thể vẫn đề xuất món cần mua nhiều nguyên liệu hoặc cùng loại protein nhưng không khớp đúng phần thịt; đây là hạn chế của ranking và catalog.

## 8. Việt hóa công thức và Translation Cache

### 8.1. Triển khai hiện tại

`scripts/translate_catalog.py` dùng Qwen3 4B để dịch tên món, tên nguyên liệu và hướng dẫn chế biến theo JSON Schema; kiểm tra số dòng nguyên liệu và số bước có khớp nguồn. Bản dịch được lưu theo recipe ID trong `data/processed/recipe_translations_vi.json`.

```json
{
  "recipe_1854": {
    "nameVi": "Bánh pie chanh",
    "ingredientsVi": ["..."],
    "stepsVi": ["..."],
    "reviewed": false
  }
}
```

Ví dụ cấu trúc; không khẳng định cache thực tế đã sửa tên trên. Log từng cho thấy Lemon Impossible Pie được dịch sai thành “Bánh quế không thể”, cần sửa thủ công thành “Bánh pie chanh” hoặc tên Việt phù hợp.

Script lưu từng bản ghi thành công bằng file tạm và `replace()` để giảm rủi ro file cache bị ghi dở; bỏ qua ID đã có. `optimized_rag.py` đọc cache và cập nhật trường hiển thị `nameVi`, `stepsVi`, `language` và tên nguyên liệu Việt còn thiếu; không thay đổi quantity/unit. Công thức chưa dịch giữ tiếng Anh (`language: en`). Kiểm tra bản dịch có đủ danh sách và đúng số lượng trước khi áp dụng; vòng cập nhật nguyên liệu phải ở bên trong vòng lặp từng recipe. Bộ đếm chỉ tăng sau khi áp dụng, log in một lần ngoài vòng lặp.

API đã kiểm thử sử dụng được một số bản dịch; chưa xác nhận số bản dịch toàn bộ catalog. `reviewed: false` vẫn là trạng thái đúng cho các bản dịch chưa được kiểm tra nội dung, ngay cả khi cấu trúc JSON hợp lệ.

### 8.2. Mở rộng dịch toàn bộ catalog (đã hướng dẫn, chưa xác nhận hoàn thành)

Thêm `--all` vào argparse của `scripts/translate_catalog.py` và sửa lựa chọn:

```python
parser.add_argument("--all", action="store_true")
# Đặt dòng trên trước args = parser.parse_args()

selected = [
    recipe for recipe in catalog
    if (args.all or recipe["nameEn"] in target_names)
    and recipe["language"] == "en"
    and recipe["id"] not in translations
]
if args.limit > 0:
    selected = selected[:args.limit]
```

Giá trị `--limit 0` chỉ có nghĩa không giới hạn sau khi đã sửa phân đoạn như trên; phiên bản cũ dùng slice `[:args.limit]` sẽ chọn 0 công thức nếu truyền 0.

```bash
cd ~/pantrymate-backend
source .venv/bin/activate
mkdir -p logs
nohup python3 -u -m scripts.translate_catalog --all --limit 0 >> logs/translation.log 2>&1 &
tail -f logs/translation.log
pgrep -af translate_catalog
```

Chạy duy nhất một tiến trình dịch để tránh hai tiến trình ghi đè cache. Nếu VM restart, chạy lại lệnh; script bỏ qua các ID đã lưu và thử lại phần chưa thành công. `nohup` không bảo vệ tiến trình khi VM bị tắt. Có thể chạy từng batch `--all --limit 10` hoặc `50` để kiểm soát chi phí. Quá trình dịch có thể ảnh hưởng hiệu năng API vì dùng chung CPU/Ollama; ưu tiên chạy offline khi không demo.

Ước tính 1–5 phút/món cho 1.299 món tương đương 21,7–108,3 giờ; con số thực phụ thuộc độ dài, token/s và lần retry. Không có bằng chứng toàn bộ bản dịch đã hoàn thành. Khi đo tiến độ, đếm giao giữa ID tiếng Anh của catalog và key trong cache, không chỉ đếm số key cache.

### 8.3. Các tầng cache khác — đề xuất, chưa xác nhận triển khai

| Tầng | Key / invalidation | Storage | Trạng thái |
|---|---|---|---|
| Translation | Recipe ID; nên bổ sung version/hash nguồn | JSON | Đã có bản cơ bản |
| Catalog | Version/mtime file | RAM | Đề xuất |
| Embedding | Model + normalized query | RAM/SQLite | Đề xuất |
| Recipe response | Tên, lượng, đơn vị, hạn sử dụng, useAI, version dữ liệu | TTL cache 5–10 phút | Đã thảo luận, chưa kiểm thử |
| Personalization | Context 3 món, model/prompt/version | RAM/SQLite | Đề xuất |

Redis chưa cần thiết cho một backend instance. Có thể dùng cachetools/SQLite; chỉ cache personalization hợp lệ, không cache fallback như thể đã sinh AI thành công. Khi thêm dữ liệu cá nhân, cache key cần giới hạn theo tài khoản/nhóm bếp phù hợp. Cache hết hạn hoặc được invalidation khi dataset, alias, bản dịch, phiên bản model/ranking thay đổi.

## 9. LLM Personalization (tùy chọn)

`services/recipe_personalizer.py` nhận kết quả retrieval và inventory, chỉ gửi context ngắn gồm tên món, nguyên liệu đủ, nguyên liệu sắp hết hạn có liên quan, nguyên liệu thiếu. Gọi Qwen3 4B một lần cho cả ba món. Schema động Pydantic `create_model()` được đặt trong hàm `personalize_recipes()`, tạo các key `recipe_1`, `recipe_2`, `recipe_3`. Cấu hình đã dùng: context 2048, output 256 token, temperature 0,1, num_thread 2, keep_alive 5m.

LLM trả lời giải thích ngắn bằng tiếng Việt; backend gán vào `aiReason`. Nếu lỗi, fallback dùng `description` có sẵn và vẫn trả kết quả 3 món. Không sửa kết quả tính toán, nguồn hoặc hướng dẫn chế biến. Cần lưu ý `useAI: true` trong response hiện phản ánh yêu cầu của client, không phải cờ đảm bảo personalization thành công; nên bổ sung `personalizationStatus` nếu client cần phân biệt fallback.

Lỗi từng gặp: schema mảng `recipeIndex` cho chỉ số sai; đổi sang key cố định; `NameError` do đặt schema động ngoài hàm khi `recipes` chưa được định nghĩa; sửa bằng cách tạo schema bên trong hàm và loại bỏ validation schema cũ. Sau khi sửa, log báo `Done reason: stop`, 57 output tokens, personalization 47,64 giây.

## 10. Benchmark và đánh giá kết quả

### 10.1. So sánh các kiến trúc và model

| Thử nghiệm thực tế | Số món | Thời gian tổng | Ghi chú |
|---|---:|---:|---|
| Qwen3 4B viết lại 3 công thức tuần tự | 3 | 507,57s | ~2,90 tokens/s trung bình; retrieval 5,17s; JSON 3/3 |
| Qwen3 1.7B viết lại 3 công thức tuần tự | 3 | 186,18s | ~6,15 tokens/s trung bình; JSON 3/3 nhưng nhiều lỗi nội dung |
| Optimized retrieval (chỉ 3 công thức chuẩn hóa) | 3 | 6,53s | Chưa có LLM personalization |
| Optimized + personalization lần lỗi đầu tiên | 3 | 35,54s | Fallback hoạt động |
| Optimized + personalization sau sửa | 3 | 49,90s | 57 output tokens, personalization 47,64s |
| FastAPI `useAI=true` | 3 | 54,99s | Có `aiReason` |
| FastAPI `useAI=false` | 3 | **0,67s** | Không sinh lời giải thích |

FastAPI chế độ nhanh hơn khoảng 82 lần trong hai request đo được (`54,99 / 0,67`), không phải cam kết SLA hoặc benchmark tải đồng thời. So sánh phiên bản chỉ 3 công thức và catalog lớn có phạm vi dữ liệu/phần sinh nội dung khác nhau. Thời gian cũng phụ thuộc cold/warm model và tài nguyên VM.

### 10.2. Benchmark catalog 1.302 món

| Test | Inventory | Ranking V2 (trước missing penalty/cache) | Sau missing penalty + translation cache |
|---|---|---:|---:|
| A | Trứng, sữa, bột mì | 2,58s | 5,10s |
| B | Thịt gà, cà chua, hành tây | 0,62s | 0,62s |
| C | Thịt heo, gạo, tỏi | 0,56s | 0,57s |

Tất cả test trả đủ 3 món. Sau khi tăng candidate từ 100 lên 500 và thêm Query Coverage + Main Ingredient Match, test A có cả 3 món khớp ba nguyên liệu. Test B/C ưu tiên món có liên quan nhóm thịt gà/heo hơn so với phiên bản trước, nhưng vẫn có món thiếu nhiều nguyên liệu. Sau missing penalty, các công thức cần mua quá nhiều nguyên liệu bị giảm ưu tiên; chất lượng vẫn phụ thuộc catalog và parser.

### 10.3. Quyết định kỹ thuật từ benchmark

- Không dùng Qwen3 1.7B để viết toàn bộ công thức: phát sinh tên/mô tả sai và hướng dẫn vô nghĩa, liệt kê nguyên liệu đã có vào danh sách thiếu.
- Không sinh lại tên, số lượng và cách nấu mỗi request bằng Qwen3 4B: quá chậm trên 2 vCPU.
- Xử lý tính toán ở Python, dịch offline và dùng catalog. LLM runtime chỉ tùy chọn giải thích.
- Dùng `useAI=false` mặc định trên Android. Có thể cho người dùng bật cá nhân hóa khi cần, hiển thị loading và cân nhắc timeout phù hợp.
- Chưa cần thêm GPU, Kubernetes hay nâng VM chỉ vì 0,67s retrieval; cần kiểm tra tải thực tế nếu mở rộng.

## 11. FastAPI REST API

### 11.1. Các endpoint đã xây dựng

| Method | Endpoint | Mục đích |
|---|---|---|
| GET | `/` | Thông tin PantryMate AI API |
| GET | `/health` | Liveness cơ bản |
| POST | `/api/recipes/suggest` | Gợi ý tối đa 3 món |
| GET | `/docs` | Swagger UI (FastAPI) |

`main.py` khai báo Pydantic `InventoryIngredient` và `RecipeSuggestRequest`. Các trường: name (1–100 ký tự), quantity (hữu hạn, ≥0), unit (1–32 ký tự), daysUntilExpiry (integer), ingredients (1–100 bản ghi), useAI (boolean, mặc định false).

Backend dùng `BoundedSemaphore(1)` giới hạn một request inference cùng lúc trên một Uvicorn process; nếu bận trả HTTP 429. Lỗi dịch vụ trả HTTP 503 và ghi log phía server. Validation request sai định dạng thông thường trả 422. Đây là giới hạn đồng thời, chưa phải rate limiter theo Firebase UID. `/health` hiện chỉ là liveness, chưa chứng minh ChromaDB và Ollama đều sẵn sàng.

### 11.2. Request mẫu đã kiểm thử

```json
{
  "ingredients": [
    {"name":"Trứng","quantity":5,"unit":"quả","daysUntilExpiry":3},
    {"name":"Sữa","quantity":500,"unit":"ml","daysUntilExpiry":1},
    {"name":"Bột mì","quantity":300,"unit":"g","daysUntilExpiry":30}
  ],
  "useAI": false
}
```

### 11.3. Response contract

```json
{
  "success": true,
  "totalRecipes": 3,
  "useAI": false,
  "responseTime": 0.67,
  "recipes": [
    {
      "sourceRecipeId": "recipe_0417",
      "name": "Bánh waffle",
      "language": "vi",
      "description": "Món ăn có 3/7 nguyên liệu đủ số lượng.",
      "ingredients": [
        {"name":"Trứng gà","canonicalName":"eggs","status":"sufficient","requiredQuantity":3,"availableQuantity":5,"missingQuantity":0,"unit":"piece"}
      ],
      "missingIngredients": [],
      "needsReview": [],
      "requiresConfirmation": true,
      "steps": ["..."],
      "scores": {"semanticScore":0.66,"queryScore":1,"mainIngredientScore":1,"ingredientScore":0.4286,"expiryScore":0.672,"quantityScore":0.4286,"missingPenalty":0.06,"finalScore":0.7309},
      "matchedInventoryNames": ["eggs","milk","wheat flour"],
      "sourceUrl": "https://en.wikibooks.org/wiki/Cookbook:Breakfast_Waffles",
      "sourceName": "Breakfast Waffles",
      "license": "CC-BY-SA-4.0"
    }
  ]
}
```

Ví dụ minh họa rút gọn chỉ một phần tử và vài trường; response thực tế có đầy đủ các món và danh sách nguyên liệu. `missingIngredients` trong mẫu rút gọn không mô phỏng đầy đủ thiếu hụt thực tế của waffle. Với `useAI=true`, mỗi món có thêm `aiReason` (có thể là fallback). Các trường quantity có thể null; Kotlin phải khai báo nullable. `requiresConfirmation` yêu cầu xác nhận trước khi tự động chuyển dữ liệu chưa review sang danh sách đi chợ.

### 11.4. Chạy và kiểm thử

Terminal 1 trên VM:

```bash
cd ~/pantrymate-backend
source .venv/bin/activate
uvicorn main:app --host 127.0.0.1 --port 8000
```

Terminal 2 trên VM:

```bash
curl http://127.0.0.1:8000/health
curl -s http://127.0.0.1:8000/api/recipes/suggest \
  -H 'Content-Type: application/json' \
  -d '{"ingredients":[{"name":"Trứng","quantity":5,"unit":"quả","daysUntilExpiry":3},{"name":"Sữa","quantity":500,"unit":"ml","daysUntilExpiry":1},{"name":"Bột mì","quantity":300,"unit":"g","daysUntilExpiry":30}],"useAI":false}' | jq
```

Trên Windows, dùng SSH tunnel để mở Swagger mà không công khai cổng FastAPI:

```powershell
ssh -N -L 8000:127.0.0.1:8000 azure@PUBLIC_IP
```

Nếu dùng SSH key, bổ sung `-i "PATH_TO_PRIVATE_KEY"`. Mở `http://localhost:8000/docs`. Khi thử trên Android Studio Emulator qua tunnel, `10.0.2.2` là địa chỉ host loopback của máy phát triển; chỉ dùng HTTP trong debug khi được cấu hình phù hợp. Không đưa SSH private key hoặc Firebase admin credentials vào GitHub.

## 12. Cấu trúc mã nguồn backend

```text
pantrymate-backend/
├── .venv/
├── main.py
├── data/
│   ├── raw/
│   │   └── recipes_parsed.mini.json
│   ├── processed/
│   │   ├── recipes_cleaned.json
│   │   ├── ingredient_aliases.json
│   │   ├── recipes_parsed_en.json
│   │   ├── recipes_normalized_vi.json
│   │   ├── recipes_normalized_vi.backup.json
│   │   ├── recipes_catalog.json
│   │   └── recipe_translations_vi.json
│   └── chroma_db/
├── scripts/
│   ├── clean_recipes.py
│   ├── ingest_recipes.py
│   ├── search_recipes.py
│   ├── hybrid_search.py
│   ├── rag_recipes.py
│   ├── normalize_recipes.py
│   ├── fix_normalized_recipes.py
│   ├── auto_parse_recipes.py
│   ├── audit_parsed_recipes.py
│   ├── expand_aliases.py
│   ├── build_recipe_catalog.py
│   ├── translate_catalog.py
│   ├── test_ingredient_matcher.py
│   ├── test_optimized_rag.py
│   └── test_recipe_catalog.py
├── services/
│   ├── __init__.py
│   ├── ingredient_parser.py
│   ├── unit_converter.py
│   ├── ingredient_matcher.py
│   ├── recipe_ranker.py
│   ├── optimized_rag.py
│   └── recipe_personalizer.py
└── logs/                         # Khi chạy translation batch
    └── translation.log
```

Một số bản backup mã nguồn đã được hướng dẫn tạo (ví dụ `ingredient_parser_v1.py`, `optimized_rag_v1.py`). `services/cache_service.py` là đề xuất bổ sung, chưa xác nhận thực hiện. Danh sách trên tổng hợp từ các file/script và lệnh trao đổi, không phải inventory trực tiếp của VM.

| File chính | Trách nhiệm |
|---|---|
| `clean_recipes.py` | Làm sạch raw recipes và giữ ID/nguồn |
| `ingest_recipes.py` | Tạo vector theo batch, lưu ChromaDB, bỏ qua ID đã index |
| `search_recipes.py` | Debug semantic search bằng terminal |
| `hybrid_search.py` | Bản hybrid đầu tiên, so khớp alias và vector |
| `rag_recipes.py` | Bản generation toàn công thức dùng cho benchmark |
| `normalize_recipes.py` | Thử nghiệm offline LLM normalization |
| `fix_normalized_recipes.py` | Sửa 3 công thức mẫu có định lượng kiểm tra được |
| `ingredient_parser.py` | Regex parser V2 |
| `auto_parse_recipes.py` / `audit_parsed_recipes.py` | Batch preprocessing và thống kê |
| `expand_aliases.py` | Mở rộng từ điển song ngữ |
| `build_recipe_catalog.py` | Chọn ứng viên parse tốt, ưu tiên bản tiếng Việt |
| `translate_catalog.py` | Dịch offline và cache theo ID |
| `unit_converter.py` | Quy đổi và so sánh dimension tương thích |
| `ingredient_matcher.py` | Kiểm tra tồn kho và tính lượng còn thiếu |
| `recipe_ranker.py` | Query/main/ingredient/expiry/quantity/semantic, missing penalty, diversity |
| `optimized_rag.py` | Runtime retrieval, lọc catalog, ranking, bản dịch, tạo response |
| `recipe_personalizer.py` | LLM reason ngắn cho cả 3 món, có fallback |
| `main.py` | FastAPI endpoint, validation và semaphore |

## 13. Kế hoạch tích hợp Android và triển khai an toàn

### 13.1. Android (chưa hoàn tất)

```text
Fragment -> ViewModel -> AiRepository -> Retrofit/OkHttp
                                   -> FastAPI trên Azure (HTTPS)
```

- Sử dụng Firebase Auth để lấy ID token và gửi header `Authorization: Bearer <ID_TOKEN>` khi backend đã triển khai xác thực.
- Lấy nguyên liệu của nhóm bếp hiện tại từ Firestore/Room; tạo request với số lượng, đơn vị, ngày còn hạn.
- DTO phải phản ánh response mới (`requiredQuantity`, `availableQuantity`, `missingQuantity`, `status`, `language`, `requiresConfirmation`, `aiReason` nullable).
- Android gửi `useAI=true` cho mỗi yêu cầu. Đặt `PANTRY_API_URL` trong `local.properties` thành URL gốc của FastAPI rồi build lại app. Retrofit gọi `POST /api/recipes/suggest` và hiển thị lời gợi ý từ `aiReason`.
- Hiển thị nguyên liệu đủ/thiếu/cần xác nhận. Người dùng chọn và xác nhận items trước khi thêm vào danh sách đi chợ; không tự trừ tồn kho chỉ khi xem gợi ý.
- Giữ tính năng danh sách đi chợ chung và xác thực người dùng hiện có.

### 13.2. Backend production-like (chưa hoàn tất)

1. Cấu hình FastAPI thành systemd service, dùng user ứng dụng không đặc quyền, `WorkingDirectory=/home/azure/pantrymate-backend`, venv Uvicorn, bind `127.0.0.1:8000`, restart on failure; lưu logs.
2. Cấu hình reverse proxy HTTPS (ví dụ Nginx/Caddy với tên miền và chứng chỉ hợp lệ); chỉ mở cổng dịch vụ HTTPS cần thiết, giữ 8000 và 11434 private. NSG/SSH giới hạn nguồn truy cập phù hợp.
3. Tích hợp Firebase Admin SDK để xác minh ID token và project ID, lấy UID đáng tin cậy; kiểm tra quyền nhóm bếp nếu backend tự đọc Firestore. Không tin `uid` do client tự gửi.
4. Thêm per-user rate limit, giới hạn request body/timeouts, error handling và readiness check. Semaphore một request hiện tại chỉ có hiệu lực ở một process; nếu mở rộng nhiều worker cần cơ chế concurrency chung.
5. Cấu hình bảo mật secrets, TLS/HTTPS, log tối thiểu không chứa token hoặc dữ liệu nhạy cảm; kiểm tra chi phí và cảnh báo Azure.

## 14. Runbook vận hành nhanh

```bash
cd ~/pantrymate-backend
source .venv/bin/activate

# Kiểm tra catalog và truy xuất
python3 -m scripts.test_ingredient_matcher
python3 -u -m scripts.test_optimized_rag
python3 -u -m scripts.test_recipe_catalog

# Chạy backend nội bộ
uvicorn main:app --host 127.0.0.1 --port 8000

# Theo dõi tài nguyên và model
free -h
ollama ps
top
sudo journalctl -u ollama -n 80 --no-pager
sudo journalctl -k --since '15 minutes ago' --no-pager | grep -Ei 'oom|out of memory|killed process'
```

| Vấn đề từng gặp | Nguyên nhân/cách xử lý |
|---|---|
| RemoteProtocolError, server disconnected | OOM trên VM 4 GB; resize 8 GB, kiểm tra log, giới hạn số model/parallel |
| Python đợi lâu, không in gì | Non-streaming generation trên CPU; theo dõi Ollama, output/elapsed, giảm lượng sinh |
| Invalid JSON EOF | Output bị cắt; tách món thành request riêng, giới hạn/prompt ngắn, validation và retry |
| Missing recipe indexes / invalid ingredient indexes | Schema mảng/ID do model sinh không ổn định; validation, dùng fixed key và gán source từ backend |
| `NameError: recipes is not defined` | Dynamic schema phải đặt trong `personalize_recipes()` |
| `NoneType object is not subscriptable` ở translation | Vòng `zip` cập nhật ingredient sai indentation; đưa vào vòng lặp recipe và kiểm tra cache |
| Log `Cached translations applied: 0` lặp nhiều lần | Đặt bộ đếm và print sau vòng lặp đúng cấp indentation |
| Nhập tiếng Việt qua SSH lỗi UTF-8 | Kiểm tra byte đầu vào/locale, dùng `stty iutf8` hoặc paste chuẩn UTF-8 |
| Gợi ý không liên quan thịt chính | Mở rộng vector candidates, query coverage, main protein ranking |
| Nguyên liệu thiếu sai hoặc đơn vị không khớp | Tính độc lập bằng Python; giữ null/incompatible và yêu cầu xác nhận |

## 15. Trạng thái và công việc cần hoàn thành

| Công việc | Trạng thái tính đến log cuối |
|---|---|
| Azure VM 8 GB và Ollama | Đã chạy |
| LLM 4B, Embedding 0.6B, benchmark 1.7B | Đã chạy/kiểm thử |
| Dataset làm sạch 3.815 công thức | Hoàn thành |
| ChromaDB 3.815 embeddings | Hoàn thành |
| Rule-based Parser V2 (60,09%) | Hoàn thành bản thử nghiệm |
| Alias và catalog 1.302 công thức | Hoàn thành bản thử nghiệm |
| Unit Converter, Quantity Matching, Expiry, Diversity | Đã kiểm thử |
| Ranking V2 và missing penalty | Đã kiểm thử |
| Translation cache một phần | Đã kiểm thử |
| Dịch toàn bộ 1.299 công thức tiếng Anh | Đã hướng dẫn chạy batch; chưa xác nhận hoàn thành |
| FastAPI nội bộ, trả 3 món | Đã kiểm thử |
| `useAI=true` / `useAI=false` | Đã kiểm thử, lần cuối 54,99s / 0,67s |
| Response/Embedding/Personalization Cache nâng cao | Đề xuất, chưa xác nhận triển khai |
| Kiểm chứng chất lượng toàn bộ parser và bản dịch | Chưa hoàn thành |
| FastAPI systemd, HTTPS, Firebase Admin auth | Chưa hoàn thành |
| Retrofit và giao diện Android, đồng bộ shopping list | Chưa hoàn thành |
| Benchmark tải, nhiều người dùng, rate limit theo UID | Chưa hoàn thành |

## 16. Tài liệu tham khảo

- Wikibooks Cookbook dataset: https://huggingface.co/datasets/gossminn/wikibooks-cookbook
- Qwen3 4B Instruct 2507: https://huggingface.co/Qwen/Qwen3-4B-Instruct-2507
- Ollama model Qwen3: https://ollama.com/library/qwen3
- Qwen3 Embedding: https://huggingface.co/Qwen/Qwen3-Embedding-0.6B
- Ollama Linux: https://docs.ollama.com/linux
- Ollama Chat API: https://docs.ollama.com/api/chat
- Ollama Embedding API: https://docs.ollama.com/api/embed
- Ollama Structured Outputs: https://docs.ollama.com/capabilities/structured-outputs
- Chroma collections/query: https://docs.trychroma.com/docs/querying-collections/query-and-get
- FastAPI: https://fastapi.tiangolo.com/
- Azure resize VM: https://learn.microsoft.com/en-us/azure/virtual-machines/windows/resize-vm
- Azure Dsv5 sizes: https://learn.microsoft.com/en-us/azure/virtual-machines/sizes/general-purpose/dsv5-series
- Firebase verify ID tokens: https://firebase.google.com/docs/auth/admin/verify-id-tokens
- Android Emulator networking: https://developer.android.com/studio/run/emulator-networking-address

## Kết luận

PantryMate đã xây dựng được prototype AI suggestion tự host trên Azure, sử dụng LLM/embedding, vector search, hybrid ranking, xử lý định lượng và REST API. Việc chuyển từ sinh toàn bộ công thức theo từng request sang xử lý offline và retrieval/ranking giúp giảm thời gian phản hồi thực tế từ 507,57 giây xuống 0,67 giây ở chế độ nhanh trong các lần thử được ghi nhận, vẫn giữ tối đa 3 món. Chế độ cá nhân hóa bằng Qwen3 là tùy chọn. Ưu tiên hiện tại là hoàn thiện dữ liệu tiếng Việt, bảo mật và triển khai backend ổn định, sau đó kết nối Retrofit và tính năng shopping list của Android. Các số liệu này là benchmark bản thử nghiệm, không thay thế kiểm thử production, tải đồng thời hoặc kiểm chứng chất lượng từng công thức.
