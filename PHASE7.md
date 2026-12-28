# Phase 7 — AI slot suggestion

Goal: a user writes what they want in normal words and gets one real free slot.
This phase uses the final version directly: the model uses a tool to read free slots from your data. No chat bot, no earlier toy version.

## The one job

- Endpoint: `POST /ai/suggest` in `booking-service`.
- Input JSON: `{ "text": "haircut Saturday morning, under 200 lei" }`
- Output JSON, fixed shape: `serviceId`, `date`, `time`, `note`.
- If nothing fits: return "no suggestion".
- The AI never books and never saves. Your normal booking flow does that after the user confirms.
- The slot in the answer must be real. The model may only choose from data you load from your database.

## What to build

1. **Endpoint and output shape.**
   - Add `POST /ai/suggest` to `booking-service`.
   - Put the key for the model API in `.env`, never in git.
   - Use the same fixed JSON shape for success and for "no suggestion".

2. **Facts in the prompt.**
   - Before calling the model, load from the database: services (id, name, description, category, duration, price, available) and the free slots for the next 14 days.
   - Send this list in the prompt.
   - Tell the model it may only choose from this list.
   - Send only what the task needs. No secrets.

3. **Tool calling (already in the design).**
   - Give the model one function: `findSlots(serviceId, date)`.
   - The function calls your own service logic and returns the real free slots for that service and date.
   - The model calls the function instead of guessing slots, then picks one slot from the result.

4. **Golden set.**
   - Write 30 real sentences by hand, each with the answer you expect (or "no suggestion").
   - File: `booking-service/src/test/resources/golden-set.jsonl`.
   - Each line has the input text and the expected serviceId, date, time, note.
   - This file is the yardstick for every change.
   - Run all 30 inputs and score = correct answers / 30. Write the score down.

5. **Guardrails.**
   - Before showing the suggestion, check in the database that the chosen slot is still free. If not, return "no suggestion".
   - Return one suggestion only.
   - Log for every call: input, output, tokens, latency (time taken).

6. **Measure.**
   - Cost per 1,000 requests.
   - p95 latency.
   - Add a budget line to the README.

7. **Write the result in the README.**
   - Score on the 30 golden inputs.
   - Cost per 1,000 requests.
   - p95 latency.
   - This table is the story for an interview.

## Rules

- No fine-tuning. The golden set is the real work, not the model.
- No AI in the booking path itself. The model suggests. Your code decides and writes.
- Store no user secrets in the prompt.
- The model output is a proposal only until your code checks it in the database.

## Where to start

1. Create the endpoint and the fixed JSON output.
2. Write the 30 golden lines in `golden-set.jsonl`.
3. Connect the model API and the `findSlots(serviceId, date)` tool.
4. Run the golden set, add the guardrails and logging, measure, and write the table in the README.
