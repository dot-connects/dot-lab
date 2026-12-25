"""Korean Play store set from draft.html: `python draft.py && python store_ko.py` -> ko/*.png (app screens = build/shots)."""
import os
import store_en

if __name__ == "__main__":
    store_en.export("draft.html", os.path.join(store_en.HERE, "ko"))
