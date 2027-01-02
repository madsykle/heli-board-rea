# Personal models in HeliBoard Labs

Labs accepts a UTF-8 text file of token counts, up to **2 MiB**. A chat archive,
a dictionary file and a model are different formats. Only import a prepared
model from a source you trust. It can reveal personal vocabulary and phrases.

## Import and check

1. Open **Advanced → Labs → Prediction shadow mode** and choose **Import model**.
2. Select the text file in Android’s document picker. Check the loaded line
   count under **Model**.
3. Enable **Prediction shadow mode** to compare the model with the original
   suggestion order. For observation alone, set **Model suggestion order** to
   **Off**. **On** applies the model ranking in eligible fields. **A-B test**
   randomly assigns a ranking per field.
4. Compare the first-slot and anywhere-on-strip rates separately after one
   and two letters. Use the A/B-only figures for the randomised comparison.
   The historical totals can include multiple models and daily use.

Export writes a copy to the destination you choose. Deleting the loaded model
does not delete your source or exported copies. Keep those files private.

## Learning from typing in Labs

**Advanced → Labs → Learn from typing** is off by default. It needs personalised
dictionaries and a text field that permits suggestions and learning. It skips
incognito, password, email and URL fields. A regular chat field can still
contain sensitive information. Turn learning off before typing private text.

| Model suggestion order | What the learner does |
| --- | --- |
| Off | Pauses learning and learned completions. |
| A-B test | Learns in the background. The original comparison keeps its existing suggestions. |
| On | Offers learned completions while typing. Space and autocorrection keep their usual behaviour. |

The learner counts fully typed words and adjacent pairs after a short delay.
The first occurrence can be stored. A pair needs two occurrences before the
second word can be suggested after one letter. A word alone needs four
occurrences and a prefix of at least two letters. The most recently used
2,048 words and 4,096 pairs fit in private app storage. Older entries can be
evicted. Neither the local file nor its counters are part of the model export.

The hit counts replay the same one- and two-letter opportunities before adding
the answer to the learner. Original uses the imported prediction with the
keyboard as fallback. Adaptive adds local completions. Changed counts differing
first choices. These estimates measure matches against fully typed words.
A live selection or correction does not train the learner.

A settings backup cannot enable the learner on restore. Confirming that you
want to disable **Personalized suggestions** clears this file and turns off
learning too. Turning off only **Learn from typing** keeps its file. **Clear learned words and pairs** deletes
the file and these comparison counters. It leaves the imported model and
HeliBoard dictionaries alone.

## Version 1 format

Use literal tabs between fields. Each marker occupies its own line, except
the final record. The three sections are required in this order.

| Line or section | Fields in order |
| --- | --- |
| First line | `v1`, optionally preceded by a UTF-8 byte order mark |
| `#U` | One word and its count, with at least one record |
| `#B` | One context token, the next word and the count |
| `#T` | Two context tokens, the next word and the count |
| Final record | `#END`, total token count and discount |

- Use lowercase letters and straight or curly apostrophes. The boundary
  marker `<s>` is valid only in context positions.
- Counts are positive signed 32-bit integers. Each word sequence must be
  unique within its section. Bigram and trigram sections may be empty.
- Total tokens must be a positive signed 64-bit integer. The discount must
  be finite and nonnegative. Include no blank lines or records after the footer.

See the [parser](app/src/main/java/helium314/keyboard/latin/LabsShadowModel.kt)
and its [synthetic examples](app/src/test/java/helium314/keyboard/latin/LabsShadowModelTest.kt).
