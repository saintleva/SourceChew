package com.github.saintleva.sourcechew.domain.utils

interface Lens<Whole, Part> {
    fun get(whole: Whole): Part
    fun set(whole: Whole, part: Part): Whole
}
