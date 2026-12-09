package com.example.focusshield

/** All the workout, warm-up, exercise and nutrition content lives here, so it is easy to edit. */
object Fitness {

    class Exercise(val name: String, val detail: String)

    /** dow: Monday = 1 ... Sunday = 7 */
    class Day(val dow: Int, val short: String, val title: String, val focus: String, val exercises: List<Exercise>)

    // 4 training days a week: Mon, Tue, Thu, Fri (Wed, Sat, Sun are rest days)
    val plan = listOf(
        Day(
            1, "Mon", "Full body + cardio", "Whole body and conditioning",
            listOf(
                Exercise("Push-ups", "3 x 10 "),
                Exercise("Burpees", "3 x 8"),
                Exercise("Bodyweight squats", "3 x 15"),
                Exercise("Triceps dips", "3 x 10"),
                Exercise("Shadowboxing", "2 x 1 min"),
                Exercise("Mountain climbers", "2 x 1 min"),
                Exercise("Russian twist", "2 x 1 min"),
                )
        ),
        Day(
            2, "Tue", "Full body + cardio", "Whole body and conditioning",
            listOf(
                Exercise("Push-ups", "3 x 10 "),
                Exercise("Burpees", "3 x 8"),
                Exercise("Bodyweight squats", "3 x 15"),
                Exercise("Triceps dips", "3 x 10"),
                Exercise("Shadowboxing", "2 x 1 min"),
                Exercise("Mountain climbers", "2 x 1 min"),
                Exercise("Russian twist", "2 x 1 min"),
            )
        ),
        Day(
            3, "Wen", "Full body + cardio", "Whole body and conditioning",
            listOf(
                Exercise("Push-ups", "3 x 10 "),
                Exercise("Burpees", "3 x 8"),
                Exercise("Bodyweight squats", "3 x 15"),
                Exercise("Triceps dips", "3 x 10"),
                Exercise("Shadowboxing", "2 x 1 min"),
                Exercise("Mountain climbers", "2 x 1 min"),
                Exercise("Russian twist", "2 x 1 min"),
            )
        ),
        Day(
            4, "Thu", "Full body + cardio", "Whole body and conditioning",
            listOf(
                Exercise("Push-ups", "3 x 10 "),
                Exercise("Burpees", "3 x 8"),
                Exercise("Bodyweight squats", "3 x 15"),
                Exercise("Triceps dips", "3 x 10"),
                Exercise("Shadowboxing", "2 x 1 min"),
                Exercise("Mountain climbers", "2 x 1 min"),
                Exercise("Russian twist", "2 x 1 min"),
                )
        ),
        Day(
            5, "Fri", "Full body + cardio", "Whole body and conditioning",
            listOf(
                Exercise("Push-ups", "3 x 10 "),
                Exercise("Burpees", "3 x 8"),
                Exercise("Bodyweight squats", "3 x 15"),
                Exercise("Triceps dips", "3 x 10"),
                Exercise("Shadowboxing", "2 x 1 min"),
                Exercise("Mountain climbers", "2 x 1 min"),
                Exercise("Russian twist", "2 x 1 min"),
            )
        ),
        Day(
            6, "Fri", "Full body + cardio", "Whole body and conditioning",
            listOf(
                Exercise("Push-ups", "3 x 10 "),
                Exercise("Burpees", "3 x 8"),
                Exercise("Bodyweight squats", "3 x 15"),
                Exercise("Triceps dips", "3 x 10"),
                Exercise("Shadowboxing", "2 x 1 min"),
                Exercise("Mountain climbers", "2 x 1 min"),
                Exercise("Russian twist", "2 x 1 min"),
        )
    )
    )

    val warmUp = listOf(
        "Bounce: 30 sec",
        "Twist: 30 sec",
        "Jumping jacks: 30 sec",
        "High knees: 30 sec",
        "Leg swings: 15 each leg",
        "Revers lunges: 30 sec",
        "Shoulder rolls: 30 sec",
        "Hip rotate: 30 sec",
    )

    val coolDown = listOf(
        "Slow walk: 3 min",
        "Quad stretch: 30 sec each leg",
        "Hamstring stretch: 30 sec each leg",
        "Chest and shoulder stretch: 30 sec",
        "Child's pose: 30 sec",
        "Slow deep breathing: 1 min"
    )
    /* /** Exercise names for every body area. */
    val library: List<Pair<String, List<String>>> = listOf(
        "Chest" to listOf("Push-ups", "Incline push-ups", "Dumbbell bench press", "Dumbbell fly", "Chest dips", "Cable crossover"),
        "Back" to listOf("Pull-ups", "Assisted pull-ups", "Bent-over row", "Lat pulldown", "Seated cable row", "Superman hold", "Deadlift"),
        "Shoulders" to listOf("Overhead press", "Lateral raises", "Front raises", "Rear delt fly", "Arnold press", "Face pulls", "Pike push-ups"),
        "Biceps" to listOf("Dumbbell curls", "Hammer curls", "Concentration curls", "Chin-ups", "Barbell curls"),
        "Triceps" to listOf("Triceps dips", "Close-grip push-ups", "Overhead triceps extension", "Triceps pushdown", "Skull crushers", "Diamond push-ups"),
        "Legs" to listOf("Squats", "Goblet squats", "Lunges", "Bulgarian split squats", "Leg press", "Romanian deadlift", "Step-ups", "Wall sit"),
        "Glutes" to listOf("Glute bridge", "Hip thrust", "Donkey kicks", "Sumo squats", "Cable kickbacks", "Fire hydrants"),
        "Calves" to listOf("Standing calf raises", "Seated calf raises", "Jump rope", "Single-leg calf raises"),
        "Core / Abs" to listOf("Plank", "Crunches", "Leg raises", "Russian twists", "Bicycle crunches", "Mountain climbers", "Dead bug", "Hanging knee raises"),
        "Cardio" to listOf("Running", "Cycling", "Jump rope", "Brisk walking", "Swimming", "Jumping jacks", "High knees"),
        "Full body & mobility" to listOf("Burpees", "Kettlebell swings", "Thrusters", "Farmer's walk", "Cat-cow stretch", "World's greatest stretch", "Hip flexor stretch")
    )*/

    val goals = listOf("Lose fat", "Build muscle", "Get stronger", "Stay fit")

    val waterGoal = 8

    val nutritionChecks = listOf(
        "Eat some carbs (Pasta, Bread, rice)",
        "Protein with every meal (Meat, Fish, Egg, Oats)",
        "No sugary drinks (only water)",
        )

    fun tips(goal: String): List<String> = when (goal) {
        "Lose fat" -> listOf(
            "Aim for a small calorie deficit, not crash dieting.",
            "Keep protein high: about 1.6-2.2 g per kg of body weight.",
            "Fill half your plate with vegetables.",
            "Limit sugary drinks and late-night snacking."
        )
        "Build muscle" -> listOf(
            "Eat slightly above your maintenance calories.",
            "Protein about 1.6-2.2 g per kg of body weight, spread over meals.",
            "Carbs around training give you energy.",
            "Sleep 7-9 hours so your muscles can recover."
        )
        "Get stronger" -> listOf(
            "Eat enough overall. Strength needs fuel.",
            "Have protein with every meal.",
            "Eat some carbs before hard sessions.",
            "Don't skip rest days."
        )
        else -> listOf(
            "Build plates with protein, carbs and vegetables.",
            "Drink water through the day (about 2-3 litres).",
            "Keep treats occasional, not forbidden.",
            "Regular meals help your energy stay steady."
        )
    }

    const val DISCLAIMER = "General tips, not medical advice. Ask a doctor or dietitian for your personal needs."
}
