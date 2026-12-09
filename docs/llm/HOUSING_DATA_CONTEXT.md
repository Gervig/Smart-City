# Smart City housing data: RAG context

The LLM API receives batches for apartment housings through `POST {LLM_API_URL}/ai/ask`.

```json
{
  "requestType": "HOUSING_CAPACITY",
  "useRag": true,
  "buildings": [
    {
      "id": "way/123",
      "numberOfLevels": 5,
      "numberOfFlats": 30,
      "heightMeters": 15.0,
      "footprintM2": 630.0
    }
  ]
}
```

Unknown fields and values outside the API limits must be omitted. A result with `error: null` may
provide `capacity`, `baselineCapacity`, `confidence`, and `reasoning`. Smart City stores only
the capacity value in `housing.capacity`; confidence and reasoning are response metadata only.
