def classify_priority(message):

    critical_words = [
        "trapped",
        "collapsed",
        "fire",
        "earthquake",
        "bleeding",
        "flood"
    ]

    high_words = [
        "injured",
        "help",
        "danger"
    ]

    message = message.lower()

    for word in critical_words:
        if word in message:
            return "CRITICAL"

    for word in high_words:
        if word in message:
            return "HIGH"

    return "NORMAL"