package com.antigravity.nimilauncher.data.plans

/** JSON form of [TravelPlans]. Decoding is strict: anything unexpected throws [IllegalArgumentException]. */
object PlanCodec {
    private const val VERSION = 1

    /** Serializes [value]. */
    fun encode(value: TravelPlans): String = Json.write(
        mapOf(
            "version" to VERSION,
            "activeId" to value.activeId,
            "plans" to value.plans.map { plan ->
                mapOf(
                    "id" to plan.id,
                    "name" to plan.name,
                    "days" to plan.days.map { day ->
                        mapOf(
                            "id" to day.id,
                            "title" to day.title,
                            "stops" to day.stops.map { stop ->
                                buildMap {
                                    put("id", stop.id)
                                    put("name", stop.name)
                                    put("lat", stop.lat)
                                    put("lon", stop.lon)
                                    put("visited", stop.visited)
                                    stop.googlePlaceId?.let { put("googlePlaceId", it) }
                                }
                            },
                        )
                    },
                )
            },
        ),
    )

    /** Reads a document written by [encode]. */
    fun decode(text: String): TravelPlans {
        val root = Json.parse(text).asObject()
        require(root["version"] == VERSION.toDouble()) { "Unknown version" }
        return TravelPlans(
            activeId = root["activeId"] as? String,
            plans = root.list("plans") { plan ->
                TravelPlan(
                    id = plan.field("id"),
                    name = plan.field("name"),
                    days = plan.list("days") { day ->
                        TravelDay(
                            id = day.field("id"),
                            title = day.field("title"),
                            stops = day.list("stops", ::stop),
                        )
                    },
                )
            },
        )
    }

    private fun stop(source: Map<*, *>): TravelStop {
        val lat: Double = source.field("lat")
        val lon: Double = source.field("lon")
        require(validCoordinates(lat, lon)) { "Coordinates out of range" }
        return TravelStop(
            source.field("id"),
            source.field("name"),
            lat,
            lon,
            source.field("visited"),
            placeId(source["googlePlaceId"]),
        )
    }

    /** Absent in files written before place IDs were kept. */
    private fun placeId(value: Any?): String? {
        if (value == null) return null
        require(value is String && value.isNotBlank() && value.length <= MAX_PLACE_ID_LENGTH) { "Bad place ID" }
        return value
    }

    private fun Any?.asObject(): Map<*, *> = requireNotNull(this as? Map<*, *>) { "Object expected" }

    private inline fun <reified T> Map<*, *>.field(key: String): T =
        requireNotNull(this[key] as? T) { "Missing field $key" }

    private fun <T> Map<*, *>.list(key: String, item: (Map<*, *>) -> T): List<T> =
        field<List<*>>(key).map { item(it.asObject()) }
}
