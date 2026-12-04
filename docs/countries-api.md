# Countries API

`GET /api/countries` returns the country codes and names loaded from `dms.app_country`.
The countries are queried during application startup and served from the application cache.

Example response:

```json
{
  "items": [
    {
      "country_code": "US",
      "country_name": "United States"
    }
  ]
}
```
