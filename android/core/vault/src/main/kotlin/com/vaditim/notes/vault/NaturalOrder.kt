package com.vaditim.notes.vault

object NaturalOrder : Comparator<String> {
    override fun compare(first: String, second: String): Int {
        var firstIndex = 0
        var secondIndex = 0
        while (firstIndex < first.length && secondIndex < second.length) {
            val firstCharacter = first[firstIndex]
            val secondCharacter = second[secondIndex]
            if (firstCharacter.isDigit() && secondCharacter.isDigit()) {
                val firstEnd = digitsEnd(first, firstIndex)
                val secondEnd = digitsEnd(second, secondIndex)
                val firstDigits = first.substring(firstIndex, firstEnd).trimStart('0')
                val secondDigits = second.substring(secondIndex, secondEnd).trimStart('0')
                if (firstDigits.length != secondDigits.length) return firstDigits.length - secondDigits.length
                val byValue = firstDigits.compareTo(secondDigits)
                if (byValue != 0) return byValue
                firstIndex = firstEnd
                secondIndex = secondEnd
                continue
            }
            val byLetter = firstCharacter.lowercaseChar().compareTo(secondCharacter.lowercaseChar())
            if (byLetter != 0) return byLetter
            firstIndex++
            secondIndex++
        }
        val byLength = (first.length - firstIndex) - (second.length - secondIndex)
        return if (byLength != 0) byLength else first.compareTo(second)
    }

    private fun digitsEnd(text: String, start: Int): Int {
        var end = start
        while (end < text.length && text[end].isDigit()) end++
        return end
    }
}
